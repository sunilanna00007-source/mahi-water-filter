package com.example.services

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.firebase.MahiRepository
import com.example.data.model.BookingRequest
import com.example.data.model.BookingStatus
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

private val Context.bookingDataStore by preferencesDataStore(name = "mahi_public_bookings")

object LocalBookingStore {
    private val KEY_PENDING_BOOKINGS = stringPreferencesKey("pending_bookings_json")

    suspend fun saveLocalBooking(context: Context, booking: BookingRequest) {
        val existing = getLocalBookings(context).toMutableList()
        existing.removeAll { it.bookingNumber == booking.bookingNumber }
        existing.add(0, booking)
        persistList(context, existing)
    }

    suspend fun getLocalBookings(context: Context): List<BookingRequest> {
        val raw = context.bookingDataStore.data.first()[KEY_PENDING_BOOKINGS].orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                BookingRequest(
                    id = obj.optString("bookingNumber"),
                    bookingNumber = obj.optString("bookingNumber"),
                    customerName = obj.optString("customerName"),
                    mobile = obj.optString("mobile"),
                    whatsappNumber = obj.optString("whatsappNumber"),
                    address = obj.optString("address"),
                    area = obj.optString("area"),
                    landmark = obj.optString("landmark"),
                    requiredJars = obj.optLong("requiredJars", 1L),
                    deliveryType = obj.optString("deliveryType", "HOME_DELIVERY"),
                    preferredTime = obj.optString("preferredTime", "Morning"),
                    instructions = obj.optString("instructions"),
                    status = obj.optString("status", BookingStatus.PENDING.name),
                    createdDateKey = obj.optString("createdDateKey", MahiRepository.todayDateKey()),
                    syncedToCloud = obj.optBoolean("syncedToCloud", false)
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun markAllSynced(context: Context) {
        val list = getLocalBookings(context).map { it.copy(syncedToCloud = true) }
        persistList(context, list)
    }

    private suspend fun persistList(context: Context, list: List<BookingRequest>) {
        val arr = JSONArray()
        list.take(50).forEach { b ->
            arr.put(
                JSONObject().apply {
                    put("bookingNumber", b.bookingNumber)
                    put("customerName", b.customerName)
                    put("mobile", b.mobile)
                    put("whatsappNumber", b.whatsappNumber)
                    put("address", b.address)
                    put("area", b.area)
                    put("landmark", b.landmark)
                    put("requiredJars", b.requiredJars)
                    put("deliveryType", b.deliveryType)
                    put("preferredTime", b.preferredTime)
                    put("instructions", b.instructions)
                    put("status", b.status)
                    put("createdDateKey", b.createdDateKey)
                    put("syncedToCloud", b.syncedToCloud)
                }
            )
        }
        context.bookingDataStore.edit { prefs ->
            prefs[KEY_PENDING_BOOKINGS] = arr.toString()
        }
    }
}
