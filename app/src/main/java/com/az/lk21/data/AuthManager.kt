package com.az.lk21.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.az.lk21.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AuthManager {

    private const val TAG = "LK21_AUTH"
    private const val USER_COLLECTION = "user"
    private const val PREF_NAME = "lk21_user_prefs"
    private const val KEY_SAVED_UID = "saved_user_uid"
    private const val KEY_SAVED_USERNAME = "saved_user_username"
    private const val KEY_SAVED_EMAIL = "saved_user_email"

    private var prefs: SharedPreferences? = null
    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    private val _currentUser = MutableStateFlow<UserProfile?>(null)
    val currentUser: StateFlow<UserProfile?> = _currentUser.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        }
        val savedUid = prefs?.getString(KEY_SAVED_UID, null)
        val savedUsername = prefs?.getString(KEY_SAVED_USERNAME, null)
        val savedEmail = prefs?.getString(KEY_SAVED_EMAIL, null)

        if (!savedUid.isNullOrBlank()) {
            // Restore local user profile IMMEDIATELY so app start is INSTANT without flicker
            val cachedProfile = UserProfile(
                uid = savedUid,
                username = savedUsername.orEmpty().ifBlank { "Pengguna LK21" },
                email = savedEmail.orEmpty()
            )
            _currentUser.value = cachedProfile
            Log.d(TAG, "⚡ INSTANTLY restored local user profile from SharedPreferences: ${cachedProfile.username}")

            // Sync with Firestore in background
            fetchUserProfile(savedUid)
        } else {
            _currentUser.value = null
        }
    }

    fun fetchUserProfile(uid: String) {
        firestore.collection(USER_COLLECTION)
            .document(uid)
            .get()
            .addOnSuccessListener { doc ->
                if (doc != null && doc.exists()) {
                    val profile = UserProfile(
                        uid = doc.getString("uid") ?: uid,
                        username = doc.getString("username") ?: "Pengguna LK21",
                        email = doc.getString("email") ?: "",
                        createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                    )
                    _currentUser.value = profile
                    saveProfileToPrefs(profile)
                    Log.d(TAG, "✅ Synced user profile from Firestore collection '$USER_COLLECTION': ${profile.username}")
                } else {
                    Log.w(TAG, "⚠️ User document with UID '$uid' not found in Firestore collection '$USER_COLLECTION'")
                    _currentUser.value = null
                    clearProfilePrefs()
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "❌ Failed to fetch user profile from Firestore: ${e.localizedMessage}")
            }
    }

    fun register(
        username: String,
        email: String,
        password: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val cleanUsername = username.trim()
        val cleanEmail = email.trim()

        if (cleanUsername.isBlank() || cleanEmail.isBlank() || password.isBlank()) {
            onError("Semua kolom wajib diisi.")
            return
        }

        _isLoading.value = true

        // 1. Check if email already exists in Firestore collection 'user'
        firestore.collection(USER_COLLECTION)
            .whereEqualTo("email", cleanEmail)
            .get()
            .addOnSuccessListener { emailQuery ->
                if (emailQuery != null && !emailQuery.isEmpty) {
                    _isLoading.value = false
                    onError("Email ini sudah terdaftar. Silakan gunakan email lain atau Login.")
                    return@addOnSuccessListener
                }

                // 2. Check if username already exists in Firestore collection 'user'
                firestore.collection(USER_COLLECTION)
                    .whereEqualTo("username", cleanUsername)
                    .get()
                    .addOnSuccessListener { usernameQuery ->
                        if (usernameQuery != null && !usernameQuery.isEmpty) {
                            _isLoading.value = false
                            onError("Username ini sudah dipakai. Silakan gunakan username lain.")
                            return@addOnSuccessListener
                        }

                        // 3. Create new user document in Firestore collection 'user'
                        val newDocRef = firestore.collection(USER_COLLECTION).document()
                        val uid = newDocRef.id

                        val userDoc = hashMapOf(
                            "uid" to uid,
                            "username" to cleanUsername,
                            "email" to cleanEmail,
                            "password" to password,
                            "createdAt" to System.currentTimeMillis()
                        )

                        newDocRef.set(userDoc)
                            .addOnSuccessListener {
                                _isLoading.value = false
                                val profile = UserProfile(
                                    uid = uid,
                                    username = cleanUsername,
                                    email = cleanEmail
                                )
                                _currentUser.value = profile
                                saveProfileToPrefs(profile)
                                Log.d(TAG, "🚀 Successfully registered & uploaded user to Firestore collection '$USER_COLLECTION' (UID: $uid)")
                                onSuccess()
                            }
                            .addOnFailureListener { e ->
                                _isLoading.value = false
                                Log.e(TAG, "❌ Failed saving user to Firestore: ${e.localizedMessage}")
                                onError(e.localizedMessage ?: "Gagal menyimpan data ke Firestore.")
                            }
                    }
                    .addOnFailureListener { e ->
                        _isLoading.value = false
                        Log.e(TAG, "❌ Error checking username: ${e.localizedMessage}")
                        onError(e.localizedMessage ?: "Gagal mengecek username.")
                    }
            }
            .addOnFailureListener { e ->
                _isLoading.value = false
                Log.e(TAG, "❌ Error checking email: ${e.localizedMessage}")
                onError(e.localizedMessage ?: "Gagal mengecek email.")
            }
    }

    fun login(
        emailOrUsername: String,
        password: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val input = emailOrUsername.trim()
        if (input.isBlank() || password.isBlank()) {
            onError("Email/Username dan Kata Sandi tidak boleh kosong.")
            return
        }

        _isLoading.value = true

        // Query by email first
        firestore.collection(USER_COLLECTION)
            .whereEqualTo("email", input)
            .get()
            .addOnSuccessListener { emailQuery ->
                if (emailQuery != null && !emailQuery.isEmpty) {
                    val matchDoc = emailQuery.documents.firstOrNull {
                        it.getString("password") == password
                    }
                    if (matchDoc != null) {
                        _isLoading.value = false
                        val uid = matchDoc.getString("uid") ?: matchDoc.id
                        val username = matchDoc.getString("username") ?: input
                        val email = matchDoc.getString("email") ?: input
                        val profile = UserProfile(uid = uid, username = username, email = email)
                        _currentUser.value = profile
                        saveProfileToPrefs(profile)
                        Log.d(TAG, "✅ Login success via email for $input")
                        onSuccess()
                        return@addOnSuccessListener
                    } else {
                        _isLoading.value = false
                        onError("Kata Sandi yang Anda masukkan salah.")
                        return@addOnSuccessListener
                    }
                }

                // Try query by username if email query returned empty
                firestore.collection(USER_COLLECTION)
                    .whereEqualTo("username", input)
                    .get()
                    .addOnSuccessListener { usernameQuery ->
                        _isLoading.value = false
                        if (usernameQuery != null && !usernameQuery.isEmpty) {
                            val matchDoc = usernameQuery.documents.firstOrNull {
                                it.getString("password") == password
                            }
                            if (matchDoc != null) {
                                val uid = matchDoc.getString("uid") ?: matchDoc.id
                                val username = matchDoc.getString("username") ?: input
                                val email = matchDoc.getString("email") ?: input
                                val profile = UserProfile(uid = uid, username = username, email = email)
                                _currentUser.value = profile
                                saveProfileToPrefs(profile)
                                Log.d(TAG, "✅ Login success via username for $input")
                                onSuccess()
                            } else {
                                onError("Kata Sandi yang Anda masukkan salah.")
                            }
                        } else {
                            onError("Pengguna dengan Email/Username tersebut tidak ditemukan.")
                        }
                    }
                    .addOnFailureListener { e ->
                        _isLoading.value = false
                        Log.e(TAG, "❌ Login query error: ${e.localizedMessage}")
                        onError("Gagal menghubungkan ke Firestore.")
                    }
            }
            .addOnFailureListener { e ->
                _isLoading.value = false
                Log.e(TAG, "❌ Login query error: ${e.localizedMessage}")
                onError("Gagal menghubungkan ke Firestore.")
            }
    }

    fun logout() {
        _currentUser.value = null
        clearProfilePrefs()
        Log.d(TAG, "🚪 User logged out")
    }

    private fun saveProfileToPrefs(profile: UserProfile) {
        prefs?.edit()
            ?.putString(KEY_SAVED_UID, profile.uid)
            ?.putString(KEY_SAVED_USERNAME, profile.username)
            ?.putString(KEY_SAVED_EMAIL, profile.email)
            ?.apply()
    }

    private fun clearProfilePrefs() {
        prefs?.edit()
            ?.remove(KEY_SAVED_UID)
            ?.remove(KEY_SAVED_USERNAME)
            ?.remove(KEY_SAVED_EMAIL)
            ?.apply()
    }
}
