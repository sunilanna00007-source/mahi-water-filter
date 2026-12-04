const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");

initializeApp();

const DATABASE_ID = "ai-studio-android-mahiwate-29c145e7-6de1-49be-88b4-af0c7851649e";
const DEFAULT_BUSINESS_ID = "mahi_water_filter";
const ADMIN_MOBILE_E164 = "+919860982535";
const ADMIN_EMAIL = "sunil.anna00007@gmail.com";
const REGION = "asia-south1";

const WHATSAPP_CLOUD_API_TOKEN = defineSecret("WHATSAPP_CLOUD_API_TOKEN");

function db() {
  return getFirestore(DATABASE_ID);
}

function normalizeIndianPhone91(raw) {
  const digits = String(raw || "").replace(/\D/g, "");
  if (digits.length === 10) return `91${digits}`;
  if (digits.length === 11 && digits.startsWith("0")) return `91${digits.slice(1)}`;
  return digits;
}

function normalizeE164(raw) {
  const trimmed = String(raw || "").trim();
  if (!trimmed) return "";
  const digits = trimmed.replace(/\D/g, "");
  if (digits.length === 10 && /^[6-9]/.test(digits)) return `+91${digits}`;
  if (digits.length === 12 && digits.startsWith("91")) return `+${digits}`;
  return trimmed.startsWith("+") ? trimmed : `+${digits}`;
}

function isBootstrappedAdminToken(token) {
  if (!token) return false;
  const phone = normalizeE164(token.phone_number || "");
  if (phone === ADMIN_MOBILE_E164) return true;
  if (token.email && token.email_verified === true && String(token.email).toLowerCase() === ADMIN_EMAIL) {
    return true;
  }
  return false;
}

async function assertOwnerOrPermittedStaff(uid, token, businessId, permissionKey) {
  const firestore = db();
  const bizRef = firestore.collection("businesses").doc(businessId);
  const bizSnap = await bizRef.get();
  if (!bizSnap.exists) {
    throw new HttpsError("not-found", `Business workspace '${businessId}' does not exist.`);
  }
  const biz = bizSnap.data();
  const isAdminDoc = (await firestore.collection("admins").doc(uid).get()).exists;
  if (biz.ownerUid === uid || isBootstrappedAdminToken(token) || isAdminDoc) {
    return { role: "OWNER", biz, staffDoc: null };
  }

  const accessSnap = await bizRef.collection("staff_access").doc(uid).get();
  if (!accessSnap.exists) {
    throw new HttpsError("permission-denied", "Only Admin or authorized Staff can perform this operation.");
  }
  const access = accessSnap.data() || {};
  const perms = access.permissions || {};
  if (permissionKey && perms[permissionKey] !== true) {
    throw new HttpsError("permission-denied", `Staff lacks permission '${permissionKey}'.`);
  }
  return { role: "DELIVERY_BOY", biz, staffDoc: access };
}

/**
 * Verifies the signed-in Firebase user (+919860982535 Admin, Staff, or Customer),
 * sets custom role claims, ensures /admins/{uid} for the main admin, and preserves existing data.
 */
exports.verifyAdminAndAssignRole = onCall({ region: REGION }, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Firebase Authentication required.");
  }
  const uid = request.auth.uid;
  const token = request.auth.token;
  const businessId = String(request.data?.businessId || DEFAULT_BUSINESS_ID);
  const requestedPortal = String(request.data?.requestedPortal || "");
  const firestore = db();
  const bizRef = firestore.collection("businesses").doc(businessId);
  const bizSnap = await bizRef.get();

  // 1. Admin check (+919860982535 or owner email or existing ownerUid)
  const isMainAdmin = isBootstrappedAdminToken(token);
  const existingOwnerUid = bizSnap.exists ? bizSnap.data().ownerUid : "";
  if (isMainAdmin || existingOwnerUid === uid || requestedPortal === "OWNER") {
    if (!isMainAdmin && bizSnap.exists && existingOwnerUid !== uid) {
      throw new HttpsError("permission-denied", "Unauthorized: Only Admin +919860982535 can sign in as Owner.");
    }
    await firestore.collection("admins").doc(uid).set(
      {
        uid,
        phone: token.phone_number || ADMIN_MOBILE_E164,
        email: token.email || "",
        role: "OWNER",
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    await getAuth().setCustomUserClaims(uid, { role: "OWNER", businessId });
    return { role: "OWNER", businessId, adminVerified: true };
  }

  // 2. Staff check
  if (requestedPortal === "DELIVERY_BOY") {
    const phoneE164 = normalizeE164(token.phone_number || "");
    const tenDigit = phoneE164.replace(/^\+91/, "");
    const staffCol = bizRef.collection("staff");
    let staffSnap = null;
    if (phoneE164) {
      const q1 = await staffCol.where("mobileE164", "==", phoneE164).limit(1).get();
      if (!q1.empty) staffSnap = q1.docs[0];
      if (!staffSnap && tenDigit.length === 10) {
        const q2 = await staffCol.where("mobile", "==", tenDigit).limit(1).get();
        if (!q2.empty) staffSnap = q2.docs[0];
      }
    }
    if (!staffSnap) {
      throw new HttpsError("not-found", "Staff mobile number not registered by Admin.");
    }
    const staffData = staffSnap.data();
    if (staffData.active === false) {
      throw new HttpsError("permission-denied", "Staff account is disabled by Admin.");
    }
    await getAuth().setCustomUserClaims(uid, { role: "DELIVERY_BOY", businessId, staffId: staffSnap.id });
    return { role: "DELIVERY_BOY", businessId, staffId: staffSnap.id };
  }

  // 3. Customer check
  await getAuth().setCustomUserClaims(uid, { role: "CUSTOMER", businessId });
  return { role: "CUSTOMER", businessId };
});

/**
 * Sends a single WhatsApp message (with optional UPI QR image) via Meta WhatsApp Business Cloud API
 * and logs delivery status in Firestore whatsapp_logs.
 */
exports.sendWhatsAppNotification = onCall(
  { region: REGION, secrets: [WHATSAPP_CLOUD_API_TOKEN] },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in required.");
    }
    const data = request.data || {};
    const businessId = String(data.businessId || DEFAULT_BUSINESS_ID);
    const customerId = String(data.customerId || "");
    const customerName = String(data.customerName || "Customer");
    const branchId = String(data.branchId || "main");
    const recipientPhone = normalizeIndianPhone91(data.recipientPhone || "");
    const messageType = String(data.messageType || "DAILY_DELIVERY");
    const messageBody = String(data.messageBody || "").trim();
    const attachQr = Boolean(data.attachQr);
    const dateKey = String(data.dateKey || new Date().toISOString().slice(0, 10));

    if (!recipientPhone || recipientPhone.length < 10) {
      throw new HttpsError("invalid-argument", "Invalid customer WhatsApp phone number.");
    }
    if (!messageBody) {
      throw new HttpsError("invalid-argument", "Message body cannot be empty.");
    }

    const { biz } = await assertOwnerOrPermittedStaff(
      request.auth.uid,
      request.auth.token,
      businessId,
      "canWhatsappMessaging"
    );

    const phoneNumberId = String(data.phoneNumberId || biz.whatsappPhoneNumberId || "").trim();
    const token = WHATSAPP_CLOUD_API_TOKEN.value() || "";
    if (!phoneNumberId || !token) {
      throw new HttpsError(
        "failed-precondition",
        "Configure Meta Phone Number ID in Settings and set WHATSAPP_CLOUD_API_TOKEN in Firebase Functions Secrets."
      );
    }

    const dedupeKey = `${customerId || recipientPhone}_${dateKey}_${messageType}`.slice(0, 120);
    const logRef = db().collection("businesses").doc(businessId).collection("whatsapp_logs").doc(dedupeKey);

    try {
      let mediaId = null;
      const qrBase64 = String(biz.upiQrBase64 || "");
      const qrStorageUrl = String(biz.upiQrStorageUrl || "");

      if (attachQr && qrBase64) {
        const buffer = Buffer.from(qrBase64, "base64");
        const form = new FormData();
        form.append("messaging_product", "whatsapp");
        form.append("file", new Blob([buffer], { type: biz.upiQrMimeType || "image/png" }), "upi_qr.png");
        const uploadResp = await fetch(`https://graph.facebook.com/v21.0/${phoneNumberId}/media`, {
          method: "POST",
          headers: { Authorization: `Bearer ${token}` },
          body: form,
        });
        const uploadJson = await uploadResp.json();
        if (uploadResp.ok && uploadJson.id) {
          mediaId = uploadJson.id;
        }
      }

      const payload = {
        messaging_product: "whatsapp",
        recipient_type: "individual",
        to: recipientPhone,
      };
      if (attachQr && mediaId) {
        payload.type = "image";
        payload.image = { id: mediaId, caption: messageBody.slice(0, 1024) };
      } else if (attachQr && qrStorageUrl.startsWith("https://")) {
        payload.type = "image";
        payload.image = { link: qrStorageUrl, caption: messageBody.slice(0, 1024) };
      } else {
        payload.type = "text";
        payload.text = { preview_url: false, body: messageBody };
      }

      const msgResp = await fetch(`https://graph.facebook.com/v21.0/${phoneNumberId}/messages`, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${token}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify(payload),
      });
      const msgJson = await msgResp.json();
      if (!msgResp.ok) {
        const errMsg = msgJson?.error?.message || `HTTP ${msgResp.status}`;
        await logRef.set(
          {
            ownerUid: biz.ownerUid,
            branchId,
            customerId,
            customerName,
            phone: recipientPhone,
            messageType,
            messageBody: messageBody.slice(0, 3900),
            qrAttached: attachQr,
            status: "FAILED",
            dedupeKey,
            errorMessage: String(errMsg).slice(0, 480),
            dateKey,
            createdAt: FieldValue.serverTimestamp(),
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
        throw new HttpsError("internal", `WhatsApp API rejected request: ${errMsg}`);
      }

      const providerMessageId = msgJson?.messages?.[0]?.id || "sent";
      await logRef.set(
        {
          ownerUid: biz.ownerUid,
          branchId,
          customerId,
          customerName,
          phone: recipientPhone,
          messageType,
          messageBody: messageBody.slice(0, 3900),
          qrAttached: attachQr,
          status: "SENT",
          dedupeKey,
          errorMessage: "",
          dateKey,
          createdAt: FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
      return { success: true, messageId: providerMessageId };
    } catch (err) {
      if (err instanceof HttpsError) throw err;
      throw new HttpsError("internal", err.message || "WhatsApp Cloud Function error");
    }
  }
);

/**
 * Atomic server-side delivery transaction updating delivery, customer balance/pending jars,
 * plant inventory summary + inventory audit ledger.
 */
exports.recordDeliveryAtomic = onCall({ region: REGION }, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Sign in required.");
  }
  const d = request.data || {};
  const businessId = String(d.businessId || DEFAULT_BUSINESS_ID);
  const customerId = String(d.customerId || "");
  const dateKey = String(d.dateKey || new Date().toISOString().slice(0, 10));
  const fullJarsDelivered = Math.max(0, parseInt(d.fullJarsDelivered || 0, 10));
  const emptyJarsReturned = Math.max(0, parseInt(d.emptyJarsReturned || 0, 10));
  const cashCollected = Math.max(0, Number(d.cashCollected || 0));
  const onlineCollected = Math.max(0, Number(d.onlineCollected || 0));
  const deliveryType = String(d.deliveryType || "HOME_DELIVERY");
  const deliveryTimeSlot = String(d.deliveryTimeSlot || "Morning");
  const deliveryBoyId = String(d.deliveryBoyId || "");
  const deliveryBoyName = String(d.deliveryBoyName || "Admin");
  const notes = String(d.notes || "");

  if (!customerId) {
    throw new HttpsError("invalid-argument", "customerId is required.");
  }

  await assertOwnerOrPermittedStaff(
    request.auth.uid,
    request.auth.token,
    businessId,
    "canDeliveryEntry"
  );

  const firestore = db();
  const bizRef = firestore.collection("businesses").doc(businessId);
  const custRef = bizRef.collection("customers").doc(customerId);

  const result = await firestore.runTransaction(async (tx) => {
    const [bizSnap, custSnap] = await Promise.all([tx.get(bizRef), tx.get(custRef)]);
    if (!bizSnap.exists || !custSnap.exists) {
      throw new HttpsError("not-found", "Business or Customer not found.");
    }
    const biz = bizSnap.data();
    const cust = custSnap.data();
    const branchId = cust.branchId || "main";
    const delivId = `${branchId}_${customerId}_${dateKey}`;
    const delivRef = bizRef.collection("deliveries").doc(delivId);
    const existingDelivSnap = await tx.get(delivRef);
    const prev = existingDelivSnap.exists ? existingDelivSnap.data() : null;

    const rate =
      deliveryType === "PLANT_PICKUP" && Number(biz.plantPickupPrice) > 0
        ? Number(biz.plantPickupPrice)
        : Number(cust.pricePerJar || biz.defaultJarPrice || 15);
    const delivFee =
      deliveryType === "HOME_DELIVERY" && fullJarsDelivered > 0 ? Number(biz.homeDeliveryFee || 0) : 0;
    const totalAmount = fullJarsDelivered * rate + delivFee;
    const collected = cashCollected + onlineCollected;
    const paymentStatus =
      collected >= totalAmount && totalAmount > 0 ? "PAID" : collected > 0 ? "PARTIAL" : totalAmount === 0 ? "PAID" : "CREDIT";

    const deltaFull = fullJarsDelivered - Number(prev?.fullJarsDelivered || 0);
    const deltaEmpty = emptyJarsReturned - Number(prev?.emptyJarsReturned || 0);
    const deltaBal = totalAmount - collected - (Number(prev?.totalAmount || 0) - Number(prev?.cashCollected || 0) - Number(prev?.onlineCollected || 0));

    const newPendingEmpty = Math.max(0, Number(cust.pendingEmptyJars || 0) + deltaFull - deltaEmpty);
    const newCustBalance = Number(cust.currentBalance || 0) + deltaBal;
    const newFullAvail = Math.max(0, Number(biz.fullJarsAvailable || 0) - deltaFull);
    const newEmptyAvail = Math.max(0, Number(biz.emptyJarsAvailable || 0) + deltaEmpty);
    const staffUids = Array.from(new Set([...(cust.staffUids || []), request.auth.uid])).slice(0, 10);

    tx.set(
      delivRef,
      {
        ownerUid: biz.ownerUid,
        branchId,
        customerId,
        customerUid: cust.customerUid || "",
        customerName: cust.name,
        customerMobile: cust.mobile || "",
        area: cust.area || "",
        dateKey,
        deliveryType,
        deliveryTimeSlot,
        fullJarsDelivered,
        emptyJarsReturned,
        pendingEmptyJarsAfter: newPendingEmpty,
        pricePerJar: rate,
        deliveryChargeApplied: delivFee,
        totalAmount,
        cashCollected,
        onlineCollected,
        paymentStatus,
        deliveryStatus: "COMPLETED",
        deliveryBoyId,
        deliveryBoyName,
        staffUids,
        whatsappSent: Boolean(prev?.whatsappSent || false),
        notes,
        createdAt: prev?.createdAt || FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    tx.update(custRef, {
      currentBalance: newCustBalance,
      pendingEmptyJars: newPendingEmpty,
      updatedAt: FieldValue.serverTimestamp(),
    });

    tx.update(bizRef, {
      fullJarsAvailable: newFullAvail,
      emptyJarsAvailable: newEmptyAvail,
      updatedAt: FieldValue.serverTimestamp(),
    });

    const invRef = bizRef.collection("inventory").doc();
    tx.set(invRef, {
      ownerUid: biz.ownerUid,
      branchId,
      dateKey,
      eventType: "DELIVERY_MOVEMENT",
      deltaFull: -deltaFull,
      deltaEmpty: deltaEmpty,
      totalJarsOwnedAfter: Number(biz.totalJarsOwned || 0),
      fullJarsAfter: newFullAvail,
      emptyJarsAfter: newEmptyAvail,
      damagedJarsAfter: Number(biz.damagedJars || 0),
      lostJarsAfter: Number(biz.lostJars || 0),
      recordedByUid: request.auth.uid,
      recordedByName: deliveryBoyName,
      notes: `${cust.name}: -${deltaFull} full, +${deltaEmpty} empty`,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    return { deliveryId: delivId, totalAmount, newCustomerBalance: newCustBalance, newPendingEmpty };
  });

  return result;
});

/**
 * Admin-only server verification of Customer UPI Payment Claim.
 */
exports.verifyCustomerPaymentServer = onCall({ region: REGION }, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Sign in required.");
  }
  const businessId = String(request.data?.businessId || DEFAULT_BUSINESS_ID);
  const paymentId = String(request.data?.paymentId || "");
  const approve = Boolean(request.data?.approve);
  if (!paymentId) {
    throw new HttpsError("invalid-argument", "paymentId is required.");
  }

  const { role } = await assertOwnerOrPermittedStaff(request.auth.uid, request.auth.token, businessId, null);
  if (role !== "OWNER") {
    throw new HttpsError("permission-denied", "Only Admin / Owner can confirm or reject payment claims.");
  }

  const firestore = db();
  const bizRef = firestore.collection("businesses").doc(businessId);
  const payRef = bizRef.collection("payments").doc(paymentId);

  return firestore.runTransaction(async (tx) => {
    const paySnap = await tx.get(payRef);
    if (!paySnap.exists) throw new HttpsError("not-found", "Payment record not found.");
    const pay = paySnap.data();
    const newStatus = approve ? "CONFIRMED" : "REJECTED";
    tx.update(payRef, { status: newStatus, updatedAt: FieldValue.serverTimestamp() });

    if (approve && pay.status !== "CONFIRMED" && pay.customerId) {
      const custRef = bizRef.collection("customers").doc(pay.customerId);
      const custSnap = await tx.get(custRef);
      if (custSnap.exists) {
        const prevBal = Number(custSnap.data().currentBalance || 0);
        tx.update(custRef, {
          currentBalance: prevBal - Number(pay.amount || 0),
          updatedAt: FieldValue.serverTimestamp(),
        });
      }
    }
    return { paymentId, status: newStatus };
  });
});
