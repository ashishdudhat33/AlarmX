package com.example.data

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.Timestamp
import kotlinx.coroutines.tasks.await

class AuthService private constructor(private val context: Context) {

    private var firebaseAuth: FirebaseAuth? = null
    var isSandboxMode: Boolean = true

    init {
        initializeFirebase()
    }

    fun refreshMode() {
        val prefs = context.getSharedPreferences("AlarmPrefs", Context.MODE_PRIVATE)
        val forceOffline = prefs.getBoolean("force_offline_sandbox", false)
        if (forceOffline) {
            isSandboxMode = true
            return
        }
        try {
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                firebaseAuth = FirebaseAuth.getInstance()
                isSandboxMode = false
            } else {
                isSandboxMode = true
            }
        } catch (e: Exception) {
            isSandboxMode = true
        }
    }

    private fun initializeFirebase() {
        val prefs = context.getSharedPreferences("AlarmPrefs", Context.MODE_PRIVATE)
        val forceOffline = prefs.getBoolean("force_offline_sandbox", false)
        if (forceOffline) {
            isSandboxMode = true
            Log.d("AuthService", "User forced Sandbox Mode via SharedPreferences.")
            return
        }
        try {
            // Check if Firebase is already initialized automatically (e.g., if google-services.json is configured)
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                firebaseAuth = FirebaseAuth.getInstance()
                isSandboxMode = false
                Log.d("AuthService", "Firebase already initialized automatically via provider.")
                return
            }

            // Retrieve configuration from build options (environment secrets)
            val apiKey = BuildConfig.FIREBASE_API_KEY
            val appId = BuildConfig.FIREBASE_APPLICATION_ID
            val projectId = BuildConfig.FIREBASE_PROJECT_ID

            val hasValidSecrets = apiKey.isNotBlank() && !apiKey.contains("PLACEHOLDER") &&
                    appId.isNotBlank() && !appId.contains("PLACEHOLDER") &&
                    projectId.isNotBlank() && !projectId.contains("PLACEHOLDER")

            if (hasValidSecrets) {
                // Initialize programmatically using dynamic secrets
                val options = FirebaseOptions.Builder()
                    .setApiKey(apiKey)
                    .setApplicationId(appId)
                    .setProjectId(projectId)
                    .build()

                FirebaseApp.initializeApp(context, options)
                firebaseAuth = FirebaseAuth.getInstance()
                isSandboxMode = false
                Log.d("AuthService", "Firebase initialized programmatically with environment secrets!")
            } else {
                Log.w("AuthService", "No valid Firebase credentials found in Environment secrets. Running in Sandbox Mock Mode.")
                isSandboxMode = true
            }
        } catch (e: Exception) {
            Log.e("AuthService", "Error initializing Firebase Auth. Falling back to Sandbox Mode.", e)
            isSandboxMode = true
        }
    }

    // Manual Email and Password User Management Sign-up
    suspend fun signUpWithEmail(email: String, name: String, password: String): AuthResult {
        if (isSandboxMode || firebaseAuth == null) {
            // Simulated Success path in environment sandbox
            return AuthResult.Success(
                userEmail = email,
                displayName = name.ifBlank { email.substringBefore("@").replaceFirstChar { it.uppercase() } },
                uid = "sandbox_user_${email.hashCode()}"
            )
        }

        return try {
            val result = firebaseAuth!!.createUserWithEmailAndPassword(email, password).await()
            val user = result.user
            if (user != null) {
                // Update FirebaseAuth user display name profile
                try {
                    val profileUpdates = com.google.firebase.auth.UserProfileChangeRequest.Builder()
                        .setDisplayName(name)
                        .build()
                    user.updateProfile(profileUpdates).await()
                    Log.d("AuthService", "Successfully updated Firebase Auth display name profile to: $name")
                } catch (pe: Exception) {
                    Log.e("AuthService", "Could not set Firebase display name profile: ${pe.message}")
                }

                // Save user metadata to 'users' collection in Firestore
                saveUserMetadataToFirestore(user.uid, user.email ?: email, name)

                AuthResult.Success(
                    userEmail = user.email ?: email,
                    displayName = name,
                    uid = user.uid
                )
            } else {
                AuthResult.Error("Failed to register: user returned null")
            }
        } catch (e: Exception) {
            AuthResult.Error(e.localizedMessage ?: "Registration failed")
        }
    }

    private suspend fun saveUserMetadataToFirestore(uid: String, email: String, name: String) {
        if (isSandboxMode) {
            Log.d("AuthService", "Sandbox active. Skipping Firestore user save.")
            return
        }
        try {
            val db = FirebaseFirestore.getInstance()
            val userDocRef = db.collection("users").document(uid)
            val metadata = hashMapOf(
                "uid" to uid,
                "email" to email,
                "displayName" to name,
                "createdAt" to Timestamp.now(),
                "role" to "user",
                "lastLogin" to Timestamp.now()
            )
            userDocRef.set(metadata).await()
            Log.d("AuthService", "Successfully saved user metadata in Firestore 'users' collection for UID: $uid")
        } catch (e: Exception) {
            Log.e("AuthService", "Error writing user metadata to Firestore users collection: ${e.message}", e)
        }
    }

    // Manual Email and Password Login
    suspend fun loginWithEmail(email: String, password: String): AuthResult {
        if (isSandboxMode || firebaseAuth == null) {
            // Simulated Success path in environment sandbox
            return AuthResult.Success(
                userEmail = email,
                displayName = email.substringBefore("@").replaceFirstChar { it.uppercase() },
                uid = "sandbox_user_${email.hashCode()}"
            )
        }

        return try {
            val result = firebaseAuth!!.signInWithEmailAndPassword(email, password).await()
            val user = result.user
            if (user != null) {
                AuthResult.Success(
                    userEmail = user.email ?: email,
                    displayName = user.displayName ?: email.substringBefore("@"),
                    uid = user.uid
                )
            } else {
                AuthResult.Error("Login returned empty session")
            }
        } catch (e: Exception) {
            AuthResult.Error(e.localizedMessage ?: "Invalid email or password")
        }
    }

    // Google Sign-In helper linking token
    suspend fun signInWithGoogleCredential(idToken: String): AuthResult {
        if (isSandboxMode || firebaseAuth == null) {
            return AuthResult.Error("Firebase is not initialized. Please add custom credentials.")
        }

        return try {
            val credential = com.google.firebase.auth.GoogleAuthProvider.getCredential(idToken, null)
            val result = firebaseAuth!!.signInWithCredential(credential).await()
            val user = result.user
            if (user != null) {
                AuthResult.Success(
                    userEmail = user.email ?: "google-auth@example.com",
                    displayName = user.displayName ?: "Google User",
                    uid = user.uid
                )
            } else {
                AuthResult.Error("Google Auth session state empty")
            }
        } catch (e: Exception) {
            AuthResult.Error(e.localizedMessage ?: "Google sign-in credential failed")
        }
    }

    // Background automatic anonymous sign-in to support seamless online sync without login pages
    suspend fun signInAnonymouslyIfNeeded(): AuthResult? {
        if (isSandboxMode || firebaseAuth == null) return null
        return try {
            val auth = firebaseAuth!!
            val currentUser = auth.currentUser
            if (currentUser == null) {
                Log.d("AuthService", "Signing in anonymously behind the scenes...")
                val result = auth.signInAnonymously().await()
                val user = result.user
                if (user != null) {
                    Log.d("AuthService", "Anonymous sign-in success. UID: ${user.uid}")
                    AuthResult.Success(
                        userEmail = "anonymous@domain.com",
                        displayName = "Guest User",
                        uid = user.uid
                    )
                } else {
                    null
                }
            } else {
                Log.d("AuthService", "User already signed in: ${currentUser.uid}")
                AuthResult.Success(
                    userEmail = currentUser.email ?: "anonymous@domain.com",
                    displayName = currentUser.displayName ?: "Guest User",
                    uid = currentUser.uid
                )
            }
        } catch (e: Exception) {
            Log.e("AuthService", "Anonymous sign-in failed: ${e.message}")
            null
        }
    }

    // Sends standard verification email to user
    suspend fun sendFirebaseEmailVerification(): Boolean {
        if (isSandboxMode || firebaseAuth == null) return true // Bypass in sandbox
        return try {
            val user = firebaseAuth?.currentUser
            if (user != null) {
                user.sendEmailVerification().await()
                Log.d("AuthService", "Firebase verification email dispatched successfully!")
                true
            } else {
                false
            }
        } catch (e: Exception) {
            Log.e("AuthService", "sendEmailVerification error: ${e.message}")
            false
        }
    }

    // Checking if user clicked the email link
    suspend fun checkFirebaseEmailVerified(): Boolean {
        if (isSandboxMode || firebaseAuth == null) return true // Sandbox is auto-verified
        return try {
            val user = firebaseAuth?.currentUser
            if (user != null) {
                user.reload().await() // Fetch latest status from server
                val verified = user.isEmailVerified
                Log.d("AuthService", "Reloaded user. Email verified status: $verified")
                verified
            } else {
                false
            }
        } catch (e: Exception) {
            Log.e("AuthService", "checkEmailVerified error: ${e.message}")
            false
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: AuthService? = null

        fun getInstance(context: Context): AuthService {
            return INSTANCE ?: synchronized(this) {
                val instance = AuthService(context.applicationContext)
                INSTANCE = instance
                instance
            }
        }
    }
}

sealed class AuthResult {
    data class Success(val userEmail: String, val displayName: String, val uid: String) : AuthResult()
    data class Error(val errorMessage: String) : AuthResult()
}
