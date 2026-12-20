package com.example.data.cloud

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException

private const val TAG = "FirestoreErrorHandler"

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE
}

object FirestoreErrorHandler {
    fun handleFirestoreError(
        error: Throwable,
        operationType: OperationType,
        path: String?
    ): String {
        val currentUser = FirebaseAuth.getInstance().currentUser
        val firestoreCode = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
            ?.code

        Log.e(
            TAG,
            "Firestore error op=${operationType.name} path=${path.orEmpty()} code=${firestoreCode?.name ?: "UNKNOWN"} uid=${currentUser?.uid ?: "none"} msg=${error.localizedMessage}"
        )

        return when (firestoreCode) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "অনুমতি নেই: এই তথ্য দেখার বা পরিবর্তনের অধিকার আপনার অ্যাকাউন্টে নেই।"
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                "ইন্টারনেট বা সার্ভার সংযোগ সাময়িকভাবে ধীর হয়েছে। একটু পর আবার চেষ্টা করুন।"
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                "ক্লাউড সংযোগে অনুমতি পাওয়া যায়নি। লোকাল মোডে চালু আছে।"
            else ->
                error.localizedMessage ?: "ক্লাউড ডাটা সিঙ্ক করতে সমস্যা হয়েছে।"
        }
    }
}
