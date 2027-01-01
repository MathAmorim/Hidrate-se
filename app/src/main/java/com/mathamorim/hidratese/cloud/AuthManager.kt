package com.mathamorim.hidratese.cloud

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.mathamorim.hidratese.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Manages optional Google Sign-In via Android Credential Manager + Firebase Auth,
 * initializes each user's isolated DEK + publicUuid in Firestore (for Crypto-Shredding),
 * and handles secure sign-out and full cloud account/key deletion.
 */
object AuthManager {

    private const val TAG = "AuthManager"

    data class CloudUser(
        val authUid: String,
        val publicUuid: String,
        val displayName: String?,
        val email: String?
    )

    sealed class AuthResult {
        data class Success(val user: CloudUser) : AuthResult()
        object Cancelled : AuthResult()
        data class Error(val message: String, val requiresRecentLogin: Boolean = false) : AuthResult()
    }

    fun getFirestore(): FirebaseFirestore =
        FirebaseFirestore.getInstance(FirebaseApp.getInstance(), CloudConstants.FIRESTORE_DATABASE_ID)

    fun currentFirebaseUser(): FirebaseUser? = runCatching {
        FirebaseAuth.getInstance().currentUser
    }.getOrNull()

    fun isSignedIn(): Boolean = currentFirebaseUser() != null

    fun getCachedCloudUser(context: Context): CloudUser? {
        val fbUser = currentFirebaseUser() ?: return null
        val publicUuid = CloudAccountPrefs.getPublicUuid(context) ?: return null
        return CloudUser(
            authUid = fbUser.uid,
            publicUuid = publicUuid,
            displayName = fbUser.displayName ?: CloudAccountPrefs.getDisplayName(context),
            email = fbUser.email ?: CloudAccountPrefs.getEmail(context)
        )
    }

    suspend fun signInWithGoogle(activity: Activity): AuthResult {
        val webClientId = runCatching {
            activity.getString(R.string.default_web_client_id)
        }.getOrNull().orEmpty()

        if (webClientId.isBlank()) {
            return AuthResult.Error("Google Sign-In client ID not configured.")
        }

        val credentialManager = CredentialManager.create(activity)
        val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInWithGoogleOption)
            .build()

        return try {
            val response = credentialManager.getCredential(
                request = request,
                context = activity
            )
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleToken = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleToken.idToken, null)
                val authResult = withContext(Dispatchers.IO) {
                    FirebaseAuth.getInstance().signInWithCredential(firebaseCred).await()
                }
                val fbUser = authResult.user
                    ?: return AuthResult.Error("Firebase sign-in returned no user.")

                val cloudUser = ensureUserKeyAndSession(activity.applicationContext, fbUser)
                AuthResult.Success(cloudUser)
            } else {
                AuthResult.Error("Unsupported credential type returned.")
            }
        } catch (_: GetCredentialCancellationException) {
            AuthResult.Cancelled
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Credential Manager sign-in failed", e)
            AuthResult.Error(e.localizedMessage ?: "Google Sign-In failed.")
        } catch (e: Exception) {
            Log.e(TAG, "Firebase sign-in or key initialization failed", e)
            AuthResult.Error(e.localizedMessage ?: "Authentication failed.")
        }
    }

    /**
     * Loads or creates the user's isolated AES-256 DEK and publicUuid in `user_keys/{authUid}`.
     */
    suspend fun ensureUserKeyAndSession(context: Context, fbUser: FirebaseUser): CloudUser =
        withContext(Dispatchers.IO) {
            val firestore = getFirestore()
            val keyDocRef = firestore
                .collection(CloudConstants.COLLECTION_USER_KEYS)
                .document(fbUser.uid)

            val snapshot = keyDocRef.get().await()
            val now = System.currentTimeMillis()
            val dekBase64: String
            val publicUuid: String

            if (snapshot.exists()) {
                dekBase64 = snapshot.getString("dek") ?: UserCryptoManager.generateUserDekBase64()
                publicUuid = snapshot.getString("publicUuid") ?: UserCryptoManager.generatePublicUuid()
                ensurePublicUuidOwnerLock(context, fbUser.uid, publicUuid)
            } else {
                dekBase64 = UserCryptoManager.generateUserDekBase64()
                publicUuid = UserCryptoManager.generatePublicUuid()
                val keyPayload = mapOf(
                    "uid" to fbUser.uid,
                    "publicUuid" to publicUuid,
                    "dek" to dekBase64,
                    "createdAt" to now,
                    "updatedAt" to now
                )
                val ownerLockPayload = mapOf(
                    "uid" to fbUser.uid,
                    "publicUuid" to publicUuid,
                    "createdAt" to now
                )
                val ownerLockRef = firestore
                    .collection(CloudConstants.COLLECTION_PUBLIC_UUID_OWNERS)
                    .document(publicUuid)
                val batch = firestore.batch()
                batch.set(ownerLockRef, ownerLockPayload)
                batch.set(keyDocRef, keyPayload)
                batch.commit().await()
                CloudAccountPrefs.setPublicOwnerLockEnsured(context, true)
            }

            CloudAccountPrefs.saveSession(
                context = context,
                authUid = fbUser.uid,
                publicUuid = publicUuid,
                userDekBase64 = dekBase64,
                displayName = fbUser.displayName,
                email = fbUser.email
            )

            CloudUser(
                authUid = fbUser.uid,
                publicUuid = publicUuid,
                displayName = fbUser.displayName,
                email = fbUser.email
            )
        }

    /**
     * Ensures `public_uuid_owners/{publicUuid}` exists for sessions created prior to Wave 3
     * so social rules (`isPublicOwner`) succeed seamlessly after an in-place app update.
     */
    suspend fun ensurePublicUuidOwnerLock(
        context: Context,
        authUid: String,
        publicUuid: String
    ) = withContext(Dispatchers.IO) {
        if (CloudAccountPrefs.isPublicOwnerLockEnsured(context)) return@withContext
        val firestore = getFirestore()
        val ownerLockRef = firestore
            .collection(CloudConstants.COLLECTION_PUBLIC_UUID_OWNERS)
            .document(publicUuid)
        // `public_uuid_owners` allows create (once) and denies update (immutable).
        // If it already exists, Firestore rejects .set() as an update, which is safe to ignore.
        val createResult = runCatching {
            ownerLockRef.set(
                mapOf(
                    "uid" to authUid,
                    "publicUuid" to publicUuid,
                    "createdAt" to System.currentTimeMillis()
                )
            ).await()
        }
        if (createResult.isSuccess) {
            CloudAccountPrefs.setPublicOwnerLockEnsured(context, true)
            return@withContext
        }
        val err = createResult.exceptionOrNull()
        if (err is FirebaseFirestoreException &&
            err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        ) {
            // Document may already exist (update is denied by immutable rules); confirm ownership.
            val verified = runCatching {
                val snap = ownerLockRef.get().await()
                snap.exists() && snap.getString("uid") == authUid
            }.getOrDefault(false)
            if (verified) {
                CloudAccountPrefs.setPublicOwnerLockEnsured(context, true)
            }
        }
    }

    suspend fun signOut(context: Context) {
        withContext(Dispatchers.IO) {
            runCatching { FirebaseAuth.getInstance().signOut() }
                .onFailure { Log.e(TAG, "Firebase signOut failed", it) }
            runCatching {
                CredentialManager.create(context.applicationContext)
                    .clearCredentialState(ClearCredentialStateRequest())
            }.onFailure { Log.e(TAG, "CredentialManager clearCredentialState failed", it) }
            CloudAccountPrefs.clearSession(context)
        }
    }

    /**
     * Crypto-Shredding account deletion:
     * 1. Deletes social profile, friend code, and mutual friendships
     * 2. Deletes `users/{authUid}` and any records in `users/{authUid}/records`
     * 3. Deletes `user_keys/{authUid}` (destroying the user's AES-256 DEK permanently) and `public_uuid_owners/{publicUuid}`
     * 4. Deletes the Firebase Auth account and clears local cloud session
     */
    suspend fun deleteCloudAccountAndData(context: Context): AuthResult =
        withContext(Dispatchers.IO) {
            val fbUser = currentFirebaseUser()
                ?: return@withContext AuthResult.Error("No signed-in account.")

            val firestore = getFirestore()
            val uid = fbUser.uid
            try {
                // 0. Remove social profile, friend code & mutual friendships while public_uuid_owners still authorizes publicUuid
                val publicUuid = CloudAccountPrefs.getPublicUuid(context)
                    ?: runCatching {
                        firestore.collection(CloudConstants.COLLECTION_USER_KEYS)
                            .document(uid)
                            .get()
                            .await()
                            .getString("publicUuid")
                    }.getOrNull()
                if (!publicUuid.isNullOrBlank()) {
                    FriendRepository.deleteSocialDataForAccount(context, publicUuid)
                }

                // 1. Delete user's encrypted records subcollection in batches
                val recordsCollection = firestore
                    .collection(CloudConstants.COLLECTION_USERS)
                    .document(uid)
                    .collection(CloudConstants.SUBCOLLECTION_RECORDS)
                val recordsSnapshot = recordsCollection.get().await()
                if (!recordsSnapshot.isEmpty) {
                    val batch = firestore.batch()
                    recordsSnapshot.documents.forEach { doc -> batch.delete(doc.reference) }
                    batch.commit().await()
                }

                // 2. Delete private user profile doc
                runCatching {
                    firestore.collection(CloudConstants.COLLECTION_USERS)
                        .document(uid)
                        .delete()
                        .await()
                }

                // 3. Crypto-Shredding: permanently delete user's DEK and publicUuid ownership lock
                firestore.collection(CloudConstants.COLLECTION_USER_KEYS)
                    .document(uid)
                    .delete()
                    .await()
                if (!publicUuid.isNullOrBlank()) {
                    runCatching {
                        firestore.collection(CloudConstants.COLLECTION_PUBLIC_UUID_OWNERS)
                            .document(publicUuid)
                            .delete()
                            .await()
                    }
                }

                // 4. Delete Firebase Auth account
                fbUser.delete().await()

                // 5. Clear local cloud session & credential state
                runCatching {
                    CredentialManager.create(context.applicationContext)
                        .clearCredentialState(ClearCredentialStateRequest())
                }
                CloudAccountPrefs.clearSession(context)

                AuthResult.Success(
                    CloudUser(
                        authUid = uid,
                        publicUuid = "",
                        displayName = null,
                        email = null
                    )
                )
            } catch (e: FirebaseAuthRecentLoginRequiredException) {
                Log.w(TAG, "Recent login required before deleting Firebase Auth account", e)
                AuthResult.Error(
                    message = e.localizedMessage ?: "Recent sign-in required.",
                    requiresRecentLogin = true
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete cloud account and data", e)
                AuthResult.Error(e.localizedMessage ?: "Failed to delete cloud account.")
            }
        }
}
