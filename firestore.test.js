const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_UID = "owner_123";
const OTHER_OWNER_UID = "other_owner_999";
const STAFF_UID = "staff_456";
const CUST_UID = "cust_789";
const OTHER_CUST_UID = "other_cust_111";
const BIZ_ID = "mahi_water_filter";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

async function seedBusinessAndActors() {
  const now = pastDate(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("businesses").doc(BIZ_ID).set({
      ownerUid: OWNER_UID,
      businessName: "MAHI WATER FILTER",
      supportPhone: "9876543210",
      upiId: "pravinharishchandra@ybl",
      defaultJarPrice: 30,
      totalJarsOwned: 200,
      fullJarsAvailable: 120,
      emptyJarsAvailable: 60,
      damagedJars: 0,
      lostJars: 0,
      publicStorefront: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("businesses").doc(BIZ_ID).collection("staff").doc("staff_1").set({
      ownerUid: OWNER_UID,
      branchId: "main",
      staffUid: STAFF_UID,
      name: "Ramesh Kumar",
      mobile: "9988776655",
      email: "ramesh@example.com",
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("businesses").doc(BIZ_ID).collection("staff_access").doc(STAFF_UID).set({
      ownerUid: OWNER_UID,
      staffUid: STAFF_UID,
      staffId: "staff_1",
      createdAt: now,
    });
    await db.collection("businesses").doc(BIZ_ID).collection("customers").doc("cust_1").set({
      ownerUid: OWNER_UID,
      branchId: "main",
      customerCode: "MWF-001",
      name: "Suresh Sharma",
      mobile: "9811122233",
      whatsappNumber: "919811122233",
      address: "12 MG Road",
      area: "Sector 4",
      category: "HOME",
      deliverySchedule: "DAILY",
      pricePerJar: 30,
      openingBalance: 100,
      currentBalance: 100,
      pendingEmptyJars: 2,
      assignedDeliveryBoyId: "staff_1",
      assignedDeliveryBoyName: "Ramesh Kumar",
      staffUids: [STAFF_UID],
      customerUid: CUST_UID,
      customerEmail: "suresh@example.com",
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("businesses").doc(BIZ_ID).collection("customers").doc("cust_2").set({
      ownerUid: OWNER_UID,
      branchId: "main",
      customerCode: "MWF-002",
      name: "Anita Verma",
      mobile: "9844455566",
      whatsappNumber: "919844455566",
      address: "44 Lake View",
      area: "Sector 9",
      category: "OFFICE",
      deliverySchedule: "DAILY",
      pricePerJar: 35,
      openingBalance: 0,
      currentBalance: 350,
      pendingEmptyJars: 4,
      customerUid: OTHER_CUST_UID,
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("businesses").doc(BIZ_ID).collection("expenses").doc("exp_1").set({
      ownerUid: OWNER_UID,
      branchId: "main",
      dateKey: "2026-12-01",
      category: "ELECTRICITY",
      title: "Plant Power Bill",
      amount: 4500,
      createdAt: now,
      updatedAt: now,
    });
  });
}

test("Unauthenticated requests are denied across collections", async () => {
  await seedBusinessAndActors();
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("businesses").doc(BIZ_ID).get());
  await assertFails(unauth.collection("businesses").doc(BIZ_ID).collection("customers").get());
  await assertFails(unauth.collection("businesses").doc(BIZ_ID).collection("expenses").get());
});

test("Owner can query, create, and update customers, deliveries, payments, and expenses", async () => {
  await seedBusinessAndActors();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    ownerDb.collection("businesses").doc(BIZ_ID).collection("customers")
      .where("ownerUid", "==", OWNER_UID).get()
  );

  await assertSucceeds(
    ownerDb.collection("businesses").doc(BIZ_ID).collection("deliveries").doc("main_cust_1_2026-12-01").set({
      ownerUid: OWNER_UID,
      branchId: "main",
      customerId: "cust_1",
      customerUid: CUST_UID,
      customerName: "Suresh Sharma",
      customerMobile: "9811122233",
      area: "Sector 4",
      dateKey: "2026-12-01",
      fullJarsDelivered: 2,
      emptyJarsReturned: 1,
      pendingEmptyJarsAfter: 3,
      pricePerJar: 30,
      totalAmount: 60,
      cashCollected: 60,
      onlineCollected: 0,
      paymentStatus: "PAID",
      deliveryStatus: "COMPLETED",
      deliveryBoyId: "staff_1",
      deliveryBoyName: "Ramesh Kumar",
      staffUids: [STAFF_UID],
      whatsappSent: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ownerDb.collection("businesses").doc(BIZ_ID).collection("expenses").doc("exp_2").set({
      ownerUid: OWNER_UID,
      branchId: "main",
      dateKey: "2026-12-01",
      category: "PETROL_DIESEL",
      title: "Delivery Van Fuel",
      amount: 1200,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject future timestamp
  await assertFails(
    ownerDb.collection("businesses").doc(BIZ_ID).collection("expenses").doc("exp_bad").set({
      ownerUid: OWNER_UID,
      branchId: "main",
      dateKey: "2026-12-01",
      category: "OTHER",
      title: "Future Expense",
      amount: 100,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: now,
    })
  );
});

test("Delivery boy can read assigned customers & log delivery, but CANNOT access expenses or bills", async () => {
  await seedBusinessAndActors();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const now = pastDate();

  // Can list assigned customers
  await assertSucceeds(
    staffDb.collection("businesses").doc(BIZ_ID).collection("customers")
      .where("staffUids", "array-contains", STAFF_UID).get()
  );

  // Cannot read unassigned customer
  await assertFails(
    staffDb.collection("businesses").doc(BIZ_ID).collection("customers").doc("cust_2").get()
  );

  // Can log delivery for assigned customer
  await assertSucceeds(
    staffDb.collection("businesses").doc(BIZ_ID).collection("deliveries").doc("main_cust_1_2026-12-01").set({
      ownerUid: OWNER_UID,
      branchId: "main",
      customerId: "cust_1",
      customerUid: CUST_UID,
      customerName: "Suresh Sharma",
      dateKey: "2026-12-01",
      fullJarsDelivered: 2,
      emptyJarsReturned: 2,
      pendingEmptyJarsAfter: 2,
      pricePerJar: 30,
      totalAmount: 60,
      cashCollected: 60,
      onlineCollected: 0,
      paymentStatus: "PAID",
      deliveryStatus: "COMPLETED",
      deliveryBoyId: "staff_1",
      deliveryBoyName: "Ramesh Kumar",
      staffUids: [STAFF_UID],
      whatsappSent: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Can update customer balance & pendingEmptyJars only
  await assertSucceeds(
    staffDb.collection("businesses").doc(BIZ_ID).collection("customers").doc("cust_1").update({
      currentBalance: 100,
      pendingEmptyJars: 2,
      updatedAt: now,
    })
  );

  // Cannot change customer pricePerJar
  await assertFails(
    staffDb.collection("businesses").doc(BIZ_ID).collection("customers").doc("cust_1").update({
      pricePerJar: 10,
      updatedAt: now,
    })
  );

  // Cannot read owner expenses
  await assertFails(
    staffDb.collection("businesses").doc(BIZ_ID).collection("expenses").doc("exp_1").get()
  );
  await assertFails(
    staffDb.collection("businesses").doc(BIZ_ID).collection("expenses").where("ownerUid", "==", OWNER_UID).get()
  );
});

test("Customer can view only own data, submit PENDING_VERIFICATION payment, and CANNOT view others or auto-confirm", async () => {
  await seedBusinessAndActors();
  const custDb = testEnv.authenticatedContext(CUST_UID).firestore();
  const now = pastDate();

  // Can read own customer profile
  await assertSucceeds(
    custDb.collection("businesses").doc(BIZ_ID).collection("customers")
      .where("customerUid", "==", CUST_UID).get()
  );

  // Cannot read another customer's profile
  await assertFails(
    custDb.collection("businesses").doc(BIZ_ID).collection("customers").doc("cust_2").get()
  );

  // Can submit pending UPI payment claim
  await assertSucceeds(
    custDb.collection("businesses").doc(BIZ_ID).collection("payments").doc("pay_claim_1").set({
      ownerUid: OWNER_UID,
      branchId: "main",
      customerId: "cust_1",
      customerUid: CUST_UID,
      customerName: "Suresh Sharma",
      dateKey: "2026-12-01",
      amount: 100,
      method: "UPI",
      paymentType: "REGULAR",
      status: "PENDING_VERIFICATION",
      referenceId: "UTR123456789",
      recordedByUid: CUST_UID,
      recordedByName: "Suresh Sharma",
      whatsappSent: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cannot auto-confirm payment directly as CONFIRMED
  await assertFails(
    custDb.collection("businesses").doc(BIZ_ID).collection("payments").doc("pay_claim_bad").set({
      ownerUid: OWNER_UID,
      branchId: "main",
      customerId: "cust_1",
      customerUid: CUST_UID,
      customerName: "Suresh Sharma",
      dateKey: "2026-12-01",
      amount: 100,
      method: "UPI",
      paymentType: "REGULAR",
      status: "CONFIRMED",
      referenceId: "FAKE",
      recordedByUid: CUST_UID,
      whatsappSent: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Can create extra jar request
  await assertSucceeds(
    custDb.collection("businesses").doc(BIZ_ID).collection("customer_requests").doc("req_1").set({
      ownerUid: OWNER_UID,
      branchId: "main",
      customerId: "cust_1",
      customerUid: CUST_UID,
      customerName: "Suresh Sharma",
      requestType: "EXTRA_JARS",
      requestedJars: 5,
      message: "Need 5 extra jars for family function",
      status: "OPEN",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Other business owner cannot access Mahi Water Filter private data", async () => {
  await seedBusinessAndActors();
  const otherDb = testEnv.authenticatedContext(OTHER_OWNER_UID).firestore();
  await assertFails(otherDb.collection("businesses").doc(BIZ_ID).collection("expenses").doc("exp_1").get());
  await assertFails(otherDb.collection("businesses").doc(BIZ_ID).collection("customers").doc("cust_1").get());
});

test("Staff permissions control panel enforces permissions in Firestore rules", async () => {
  await seedBusinessAndActors();
  const now = pastDate();

  // Restrict staff permissions explicitly
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc(BIZ_ID).collection("staff_access").doc(STAFF_UID).update({
      permissions: {
        canDeliveryEntry: false,
        canPaymentEntry: false,
        canExpenses: false,
        canCustomerBooking: false,
      },
    });
  });

  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();

  // Denied delivery creation when canDeliveryEntry == false
  await assertFails(
    staffDb.collection("businesses").doc(BIZ_ID).collection("deliveries").doc("del_denied").set({
      ownerUid: OWNER_UID,
      branchId: "main",
      customerId: "cust_1",
      customerUid: CUST_UID,
      customerName: "Suresh Sharma",
      dateKey: "2026-12-01",
      deliveryType: "HOME_DELIVERY",
      deliveryTimeSlot: "Morning",
      fullJarsDelivered: 2,
      emptyJarsReturned: 1,
      pendingEmptyJarsAfter: 3,
      pricePerJar: 15,
      deliveryChargeApplied: 20,
      totalAmount: 50,
      cashCollected: 0,
      onlineCollected: 0,
      paymentStatus: "CREDIT",
      deliveryStatus: "COMPLETED",
      deliveryBoyId: "staff_1",
      deliveryBoyName: "Ramesh Kumar",
      staffUids: [STAFF_UID],
      whatsappSent: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Denied booking list when canCustomerBooking == false
  await assertFails(
    staffDb.collection("businesses").doc(BIZ_ID).collection("bookings").where("ownerUid", "==", OWNER_UID).get()
  );

  // Enable canCustomerBooking & canExpenses and re-verify
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("businesses").doc(BIZ_ID).collection("staff_access").doc(STAFF_UID).update({
      permissions: {
        canDeliveryEntry: true,
        canPaymentEntry: true,
        canExpenses: true,
        canCustomerBooking: true,
      },
    });
  });

  await assertSucceeds(
    staffDb.collection("businesses").doc(BIZ_ID).collection("expenses").doc("exp_1").get()
  );
  await assertSucceeds(
    staffDb.collection("businesses").doc(BIZ_ID).collection("bookings").doc("bk_test_1").set({
      ownerUid: OWNER_UID,
      bookingNumber: "MWF-BK-9001",
      customerName: "Sunil Patil",
      mobile: "9860982535",
      whatsappNumber: "9860982535",
      address: "Station Road",
      area: "Main Market",
      landmark: "Near Bus Stand",
      requiredJars: 2,
      deliveryType: "PLANT_PICKUP",
      preferredTime: "Morning",
      instructions: "Call on arrival",
      status: "PENDING",
      createdDateKey: "2026-12-01",
      syncedToCloud: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("APK management allows Owner publish/manage and lets users read published releases & log downloads", async () => {
  await seedBusinessAndActors();
  const now = pastDate();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const custDb = testEnv.authenticatedContext(CUST_UID).firestore();

  // Owner creates published and unpublished APK releases
  await assertSucceeds(
    ownerDb.collection("businesses").doc(BIZ_ID).collection("apk_releases").doc("rel_v2").set({
      ownerUid: OWNER_UID,
      versionName: "2.0",
      versionCode: 2,
      releaseDate: "2026-12-01",
      downloadUrl: "https://example.com/mahi-v2.apk",
      localFileName: "MahiWaterFilter_v2.0.apk",
      fileSizeBytes: 12000000,
      updateNotes: "Added APK auto-update banner",
      published: true,
      isBackup: false,
      uploadedByName: "Admin",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    ownerDb.collection("businesses").doc(BIZ_ID).collection("apk_releases").doc("rel_draft").set({
      ownerUid: OWNER_UID,
      versionName: "2.1-beta",
      versionCode: 3,
      releaseDate: "2026-12-01",
      downloadUrl: "",
      localFileName: "",
      fileSizeBytes: 0,
      updateNotes: "Internal draft",
      published: false,
      isBackup: false,
      uploadedByName: "Admin",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Customer can read published release, cannot read unpublished draft, cannot create release
  await assertSucceeds(
    custDb.collection("businesses").doc(BIZ_ID).collection("apk_releases").doc("rel_v2").get()
  );
  await assertFails(
    custDb.collection("businesses").doc(BIZ_ID).collection("apk_releases").doc("rel_draft").get()
  );
  await assertFails(
    custDb.collection("businesses").doc(BIZ_ID).collection("apk_releases").doc("rel_fake").set({
      ownerUid: OWNER_UID,
      versionName: "9.9",
      versionCode: 99,
      published: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Customer can create download log for themselves, cannot view all download logs
  await assertSucceeds(
    custDb.collection("businesses").doc(BIZ_ID).collection("apk_downloads").doc("dl_1").set({
      ownerUid: OWNER_UID,
      releaseId: "rel_v2",
      versionName: "2.0",
      versionCode: 2,
      downloadedByUid: CUST_UID,
      downloadedByName: "Suresh Sharma",
      role: "CUSTOMER",
      source: "WEBSITE",
      dateKey: "2026-12-01",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    custDb.collection("businesses").doc(BIZ_ID).collection("apk_downloads").where("ownerUid", "==", OWNER_UID).get()
  );
  await assertSucceeds(
    ownerDb.collection("businesses").doc(BIZ_ID).collection("apk_downloads").where("ownerUid", "==", OWNER_UID).get()
  );
});

test("Disabled or deleted staff lose Firestore access immediately when staff_access is removed", async () => {
  await seedBusinessAndActors();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();

  // Active staff can read assigned customer
  await assertSucceeds(
    staffDb.collection("businesses").doc(BIZ_ID).collection("customers").doc("cust_1").get()
  );

  // Admin disables staff -> deletes staff_access/{STAFF_UID} and marks active=false
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  await assertSucceeds(
    ownerDb.collection("businesses").doc(BIZ_ID).collection("staff").doc("staff_1").update({
      active: false,
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    ownerDb.collection("businesses").doc(BIZ_ID).collection("staff_access").doc(STAFF_UID).delete()
  );

  // Disabled staff can no longer read business or bookings or create deliveries
  await assertFails(
    staffDb.collection("businesses").doc(BIZ_ID).collection("bookings").where("ownerUid", "==", OWNER_UID).get()
  );
  await assertFails(
    staffDb.collection("businesses").doc(BIZ_ID).collection("deliveries").doc("del_blocked").set({
      ownerUid: OWNER_UID,
      branchId: "main",
      customerId: "cust_1",
      customerUid: CUST_UID,
      customerName: "Suresh Sharma",
      dateKey: "2026-12-01",
      fullJarsDelivered: 1,
      emptyJarsReturned: 0,
      pendingEmptyJarsAfter: 3,
      pricePerJar: 30,
      totalAmount: 30,
      cashCollected: 0,
      onlineCollected: 0,
      paymentStatus: "CREDIT",
      deliveryStatus: "COMPLETED",
      staffUids: [STAFF_UID],
      whatsappSent: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Admin Phone OTP (+919860982535) gets full access & OWNER profile while preserving data and denying non-admin phone", async () => {
  await seedBusinessAndActors();
  const now = pastDate();
  const adminPhoneUid = "admin_phone_uid";
  const adminPhoneDb = testEnv.authenticatedContext(adminPhoneUid, {
    phone_number: "+919860982535",
    firebase: { sign_in_provider: "phone" },
  }).firestore();

  const intruderPhoneDb = testEnv.authenticatedContext("intruder_phone_uid", {
    phone_number: "+919999999999",
    firebase: { sign_in_provider: "phone" },
  }).firestore();

  // Admin phone automatically creates OWNER user profile and accesses pre-existing business/customers/expenses
  await assertSucceeds(
    adminPhoneDb.collection("users").doc(adminPhoneUid).set({
      userId: adminPhoneUid,
      email: "",
      displayName: "Mahi Admin (+919860982535)",
      role: "OWNER",
      businessId: BIZ_ID,
      linkedCustomerId: "",
      linkedStaffId: "",
      preferredLanguage: "EN",
      createdAt: now,
      updatedAt: now,
    })
  );
  const bizSnap = await assertSucceeds(adminPhoneDb.collection("businesses").doc(BIZ_ID).get());
  if (!bizSnap.exists || bizSnap.data().businessName !== "MAHI WATER FILTER") {
    throw new Error("Expected existing business document to be preserved");
  }
  await assertSucceeds(
    adminPhoneDb.collection("businesses").doc(BIZ_ID).collection("customers").doc("cust_1").get()
  );
  await assertSucceeds(
    adminPhoneDb.collection("businesses").doc(BIZ_ID).collection("customers").doc("cust_1").update({
      notes: "Verified by +919860982535 Admin",
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    adminPhoneDb.collection("businesses").doc(BIZ_ID).collection("expenses").where("ownerUid", "==", OWNER_UID).get()
  );

  // Non-admin phone cannot read expenses or customers
  await assertFails(
    intruderPhoneDb.collection("businesses").doc(BIZ_ID).collection("expenses").doc("exp_1").get()
  );
  await assertFails(
    intruderPhoneDb.collection("businesses").doc(BIZ_ID).collection("customers").doc("cust_1").get()
  );
});

test("Registered Staff and Customer Phone OTP can query by mobile, link UID, and remain strictly isolated", async () => {
  await seedBusinessAndActors();
  const now = pastDate();

  // Seed unlinked staff & customer with 10-digit mobile numbers
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("businesses").doc(BIZ_ID).collection("staff").doc("staff_phone_2").set({
      ownerUid: OWNER_UID,
      branchId: "main",
      staffUid: "",
      name: "Mahesh Driver",
      mobile: "9765432100",
      mobileE164: "+919765432100",
      email: "",
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("businesses").doc(BIZ_ID).collection("customers").doc("cust_phone_3").set({
      ownerUid: OWNER_UID,
      branchId: "main",
      customerCode: "MWF-003",
      name: "Kavita Joshi",
      mobile: "9822001122",
      mobileE164: "+919822001122",
      whatsappNumber: "9822001122",
      address: "Station Chowk",
      area: "East",
      category: "HOME",
      deliverySchedule: "DAILY",
      pricePerJar: 20,
      openingBalance: 40,
      currentBalance: 40,
      pendingEmptyJars: 1,
      customerUid: "",
      customerEmail: "",
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    });
  });

  const staffPhoneUid = "staff_otp_uid_2";
  const staffPhoneDb = testEnv.authenticatedContext(staffPhoneUid, {
    phone_number: "+919765432100",
    firebase: { sign_in_provider: "phone" },
  }).firestore();

  // Staff can query their own staff record by mobile or mobileE164, link staffUid, and create staff_access
  await assertSucceeds(
    staffPhoneDb.collection("businesses").doc(BIZ_ID).collection("staff")
      .where("mobile", "==", "9765432100").get()
  );
  await assertSucceeds(
    staffPhoneDb.collection("businesses").doc(BIZ_ID).collection("staff")
      .where("mobileE164", "==", "+919765432100").get()
  );
  await assertSucceeds(
    staffPhoneDb.collection("businesses").doc(BIZ_ID).collection("staff").doc("staff_phone_2").update({
      staffUid: staffPhoneUid,
      updatedAt: pastDate(),
    })
  );
  await assertSucceeds(
    staffPhoneDb.collection("businesses").doc(BIZ_ID).collection("staff_access").doc(staffPhoneUid).set({
      ownerUid: OWNER_UID,
      staffUid: staffPhoneUid,
      staffId: "staff_phone_2",
      createdAt: pastDate(),
    })
  );

  // Customer OTP can query own record by mobile or mobileE164, link customerUid, and CANNOT read cust_2
  const custPhoneUid = "cust_otp_uid_3";
  const custPhoneDb = testEnv.authenticatedContext(custPhoneUid, {
    phone_number: "+919822001122",
    firebase: { sign_in_provider: "phone" },
  }).firestore();

  await assertSucceeds(
    custPhoneDb.collection("businesses").doc(BIZ_ID).collection("customers")
      .where("mobile", "==", "9822001122").get()
  );
  await assertSucceeds(
    custPhoneDb.collection("businesses").doc(BIZ_ID).collection("customers").doc("cust_phone_3").update({
      customerUid: custPhoneUid,
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    custPhoneDb.collection("businesses").doc(BIZ_ID).collection("customers").doc("cust_2").get()
  );
});

test("Inventory ledger, permissions matrix, Business branding Storage URLs, and Bill PDF URLs enforce role isolation", async () => {
  await seedBusinessAndActors();
  const now = pastDate();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const custDb = testEnv.authenticatedContext(CUST_UID).firestore();

  // Owner updates business branding Storage paths/URLs
  await assertSucceeds(
    ownerDb.collection("businesses").doc(BIZ_ID).update({
      upiQrStoragePath: "businesses/mahi_water_filter/branding/original_upi_qr.png",
      upiQrStorageUrl: "https://firebasestorage.googleapis.com/v0/b/demo/o/qr.png",
      businessLogoStoragePath: "businesses/mahi_water_filter/branding/business_logo.png",
      businessLogoUrl: "https://firebasestorage.googleapis.com/v0/b/demo/o/logo.png",
      cloudFunctionsRegion: "asia-south1",
      updatedAt: now,
    })
  );

  // Owner creates a bill with Storage PDF link; customer can read own bill, cannot modify it
  await assertSucceeds(
    ownerDb.collection("businesses").doc(BIZ_ID).collection("bills").doc("bill_pdf_1").set({
      ownerUid: OWNER_UID,
      branchId: "main",
      customerId: "cust_1",
      customerUid: CUST_UID,
      customerName: "Suresh Sharma",
      billNumber: "INV-202612-001",
      billingCycle: "MONTHLY",
      startDate: "2026-12-01",
      endDate: "2026-12-31",
      totalJars: 30,
      totalAmount: 900,
      previousBalance: 100,
      paymentsReceived: 500,
      closingBalance: 500,
      status: "PARTIAL",
      pdfStoragePath: "businesses/mahi_water_filter/bills/cust_1/INV-202612-001.pdf",
      pdfDownloadUrl: "https://firebasestorage.googleapis.com/v0/b/demo/o/bill.pdf",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    custDb.collection("businesses").doc(BIZ_ID).collection("bills").doc("bill_pdf_1").get()
  );
  await assertFails(
    custDb.collection("businesses").doc(BIZ_ID).collection("bills").doc("bill_pdf_1").update({
      status: "PAID",
      updatedAt: pastDate(),
    })
  );

  // Staff with canDeliveryEntry can create inventory ledger entry; customer cannot read/create inventory
  await assertSucceeds(
    staffDb.collection("businesses").doc(BIZ_ID).collection("inventory").doc("inv_1").set({
      ownerUid: OWNER_UID,
      branchId: "main",
      dateKey: "2026-12-01",
      eventType: "DELIVERY_MOVEMENT",
      deltaFull: -2,
      deltaEmpty: 2,
      totalJarsOwnedAfter: 200,
      fullJarsAfter: 118,
      emptyJarsAfter: 62,
      damagedJarsAfter: 0,
      lostJarsAfter: 0,
      recordedByUid: STAFF_UID,
      recordedByName: "Ramesh Kumar",
      notes: "Delivered 2 jars to Suresh",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    custDb.collection("businesses").doc(BIZ_ID).collection("inventory").doc("inv_1").get()
  );

  // Owner writes permissions matrix doc; assigned staff can read own permission doc, customer cannot
  await assertSucceeds(
    ownerDb.collection("businesses").doc(BIZ_ID).collection("permissions").doc("staff_1").set({
      ownerUid: OWNER_UID,
      targetType: "STAFF",
      targetId: "staff_1",
      staffUid: STAFF_UID,
      role: "DELIVERY_BOY",
      permissions: {
        canDeliveryEntry: true,
        canPaymentEntry: true,
        canExpenses: false,
      },
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    staffDb.collection("businesses").doc(BIZ_ID).collection("permissions").doc("staff_1").get()
  );
  await assertFails(
    custDb.collection("businesses").doc(BIZ_ID).collection("permissions").doc("staff_1").get()
  );
  await assertFails(
    staffDb.collection("businesses").doc(BIZ_ID).collection("permissions").doc("staff_1").update({
      permissions: { canExpenses: true },
      updatedAt: pastDate(),
    })
  );
});
test("Signed-in user checking nonexistent business doc does not throw PERMISSION_DENIED and unauthenticated fails", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("businesses").doc(BIZ_ID).get());

  const adminEmailDb = testEnv.authenticatedContext("admin_google_uid", {
    email: "sunil.anna00007@gmail.com",
    email_verified: true,
  }).firestore();
  const snap = await assertSucceeds(adminEmailDb.collection("businesses").doc(BIZ_ID).get());
  if (snap.exists) {
    throw new Error("Expected nonexistent business doc before bootstrap");
  }
});
