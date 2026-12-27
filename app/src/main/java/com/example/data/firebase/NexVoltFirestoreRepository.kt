package com.example.data.firebase

import com.example.data.seed.StarterEvsSeed
import com.example.domain.model.BookingRecord
import com.example.domain.model.ChargingSessionRecord
import com.example.domain.model.ChargingStation
import com.example.domain.model.ConnectorType
import com.example.domain.model.EvVehicle
import com.example.domain.model.FavouriteStation
import com.example.domain.model.PreferredSpeed
import com.example.domain.model.UserProfile
import com.example.domain.model.VehicleType
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class NexVoltFirestoreRepository(
    private val db: FirebaseFirestore,
) {
    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    private fun isFirestoreFailure(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    suspend fun ensureUserBootstrapped(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val profileRef = db.collection("users").document(uid)
        return try {
            val snap = profileRef.get().await()
            val user = auth.currentUser
            if (!snap.exists()) {
                val displayName = (user?.displayName?.takeIf { it.isNotBlank() } ?: "NexVolt Driver").take(80)
                val email = (user?.email ?: "").take(120)
                val photoUrl = (user?.photoUrl?.toString() ?: "").take(500)
                val profileMap = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", displayName)
                    if (email.isNotBlank()) put("email", email)
                    if (photoUrl.isNotBlank()) put("photoUrl", photoUrl)
                    put("activeVehicleId", "preset_nexon_ev_45")
                    put("minArrivalSoc", 15)
                    put("preferredSpeed", PreferredSpeed.ALL.name)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                profileRef.set(profileMap).await()
            }

            // Seed starter Indian EVs if garage is empty
            val vehiclesRef = profileRef.collection("vehicles")
            val existingVehicles = vehiclesRef.limit(1).get().await()
            if (existingVehicles.isEmpty) {
                val batch = db.batch()
                for ((docId, vehicle) in StarterEvsSeed.starterVehicles(uid)) {
                    val vMap = mapOf(
                        "userId" to uid,
                        "name" to vehicle.name.take(60),
                        "make" to vehicle.make.take(40),
                        "batteryCapacityKwh" to vehicle.batteryCapacityKwh,
                        "efficiencyKmPerKwh" to vehicle.efficiencyKmPerKwh,
                        "maxDcPowerKw" to vehicle.maxDcPowerKw,
                        "connectorType" to vehicle.connectorType,
                        "currentSocPercent" to vehicle.currentSocPercent,
                        "active" to vehicle.active,
                        "starterPreset" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    batch.set(vehiclesRef.document(docId), vMap)
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, profileRef.path)
            Result.failure(e)
        }
    }

    fun observeProfile(uid: String): Flow<UserProfile?> = flow {
        if (uid.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = isFirestoreFailure(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun updateProfilePreferences(minArrivalSoc: Int, preferredSpeed: PreferredSpeed): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid)
        return try {
            docRef.update(
                mapOf(
                    "minArrivalSoc" to minArrivalSoc.coerceIn(5, 50),
                    "preferredSpeed" to preferredSpeed.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeVehicles(uid: String): Flow<List<EvVehicle>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/vehicles"
        emitAll(
            db.collection("users").document(uid).collection("vehicles")
                .snapshots()
                .map { snap ->
                    snap.toObjects(EvVehicle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareByDescending<EvVehicle> { it.active }.thenBy { it.name })
                }
                .catch { error ->
                    val fsError = isFirestoreFailure(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addVehicle(
        name: String,
        make: String,
        batteryCapacityKwh: Double,
        efficiencyKmPerKwh: Double,
        maxDcPowerKw: Double,
        connectorType: ConnectorType,
        currentSocPercent: Int,
        vehicleType: VehicleType = VehicleType.CAR,
        setActive: Boolean = false,
        allExistingIds: List<String> = emptyList(),
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docId = "ev_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val docRef = db.collection("users").document(uid).collection("vehicles").document(docId)
        return try {
            val payload = mapOf(
                "userId" to uid,
                "name" to name.trim().take(60).ifBlank { if (vehicleType == VehicleType.TWO_WHEELER) "My EV Scooter" else "My EV" },
                "make" to make.trim().take(40).ifBlank { "Custom" },
                "batteryCapacityKwh" to batteryCapacityKwh.coerceIn(0.5, 200.0),
                "efficiencyKmPerKwh" to efficiencyKmPerKwh.coerceIn(1.0, 80.0),
                "maxDcPowerKw" to maxDcPowerKw.coerceIn(0.5, 500.0),
                "connectorType" to connectorType.name,
                "vehicleType" to vehicleType.name,
                "currentSocPercent" to currentSocPercent.coerceIn(0, 100),
                "active" to setActive,
                "starterPreset" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            if (setActive) {
                setActiveVehicle(docId, (allExistingIds + docId).distinct())
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun setActiveVehicle(targetId: String, allVehicleIds: List<String>): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val userRef = db.collection("users").document(uid)
        return try {
            val batch = db.batch()
            val col = userRef.collection("vehicles")
            for (vid in allVehicleIds) {
                batch.update(
                    col.document(vid),
                    mapOf("active" to (vid == targetId), "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.update(
                userRef,
                mapOf("activeVehicleId" to targetId, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateVehicleSoc(vehicleId: String, socPercent: Int): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("vehicles").document(vehicleId)
        return try {
            docRef.update(
                mapOf(
                    "currentSocPercent" to socPercent.coerceIn(0, 100),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteVehicle(vehicleId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("vehicles").document(vehicleId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeFavourites(uid: String): Flow<List<FavouriteStation>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/favourites"
        emitAll(
            db.collection("users").document(uid).collection("favourites")
                .snapshots()
                .map { snap -> snap.toObjects(FavouriteStation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = isFirestoreFailure(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun toggleFavourite(station: ChargingStation, currentlyFavourite: Boolean): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("favourites").document(station.id)
        return try {
            if (currentlyFavourite) {
                docRef.delete().await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "stationId" to station.id,
                    "name" to station.name.take(100),
                    "operator" to station.operator.take(60),
                    "locality" to station.locality.take(60),
                    "maxPowerKw" to station.maxPowerKw.coerceIn(1.0, 500.0),
                    "pricePerKwh" to station.minPricePerKwh.coerceIn(0.0, 200.0),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (currentlyFavourite) OperationType.DELETE else OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeSessions(uid: String): Flow<List<ChargingSessionRecord>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/sessions"
        emitAll(
            db.collection("users").document(uid).collection("sessions")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snap -> snap.toObjects(ChargingSessionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = isFirestoreFailure(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun startDemoSession(
        vehicleId: String,
        vehicleName: String,
        station: ChargingStation,
        connectorType: ConnectorType,
        startSocPercent: Int,
        initialPowerKw: Double,
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docId = "sess_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val docRef = db.collection("users").document(uid).collection("sessions").document(docId)
        return try {
            val payload = mapOf(
                "userId" to uid,
                "vehicleId" to vehicleId.take(128).ifBlank { "default_ev" },
                "vehicleName" to vehicleName.take(80),
                "stationId" to station.id.take(128),
                "stationName" to station.name.take(100),
                "locality" to station.locality.take(60),
                "connectorType" to connectorType.name,
                "startSocPercent" to startSocPercent.coerceIn(0, 100),
                "endSocPercent" to startSocPercent.coerceIn(0, 100),
                "energyKwh" to 0.0,
                "avgPowerKw" to initialPowerKw.coerceIn(0.0, 500.0),
                "durationSeconds" to 0,
                "estimatedCostInr" to 0.0,
                "demoSession" to true,
                "status" to "ACTIVE",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun finalizeDemoSession(
        sessionId: String,
        endSocPercent: Int,
        energyKwh: Double,
        avgPowerKw: Double,
        durationSeconds: Int,
        estimatedCostInr: Double,
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("sessions").document(sessionId)
        return try {
            docRef.update(
                mapOf(
                    "endSocPercent" to endSocPercent.coerceIn(0, 100),
                    "energyKwh" to energyKwh.coerceIn(0.0, 250.0),
                    "avgPowerKw" to avgPowerKw.coerceIn(0.0, 500.0),
                    "durationSeconds" to durationSeconds.coerceIn(0, 86400),
                    "estimatedCostInr" to estimatedCostInr.coerceIn(0.0, 50000.0),
                    "status" to "COMPLETED",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeBookings(uid: String): Flow<List<BookingRecord>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/bookings"
        emitAll(
            db.collection("users").document(uid).collection("bookings")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snap -> snap.toObjects(BookingRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = isFirestoreFailure(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createDemoBooking(
        station: ChargingStation,
        connectorType: ConnectorType,
        slotLabel: String,
        estimatedKwh: Double,
        pricePerKwh: Double,
        upiId: String,
    ): Result<BookingRecord> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docId = "bk_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val invoiceNo = "NV-INV-${(1000..9999).random()}"
        val upiRef = "UPI-${upiId.take(24)}-${(100000..999999).random()}"
        val total = (estimatedKwh * pricePerKwh).coerceIn(0.0, 50000.0)
        val docRef = db.collection("users").document(uid).collection("bookings").document(docId)
        return try {
            val payload = mapOf(
                "userId" to uid,
                "stationId" to station.id.take(128),
                "stationName" to station.name.take(100),
                "locality" to station.locality.take(60),
                "operator" to station.operator.take(60),
                "connectorType" to connectorType.name,
                "slotLabel" to slotLabel.take(60),
                "estimatedKwh" to estimatedKwh.coerceIn(1.0, 200.0),
                "pricePerKwh" to pricePerKwh.coerceIn(0.0, 200.0),
                "totalCostInr" to total,
                "upiRef" to upiRef.take(80),
                "invoiceNumber" to invoiceNo.take(40),
                "demoPayment" to true,
                "status" to "CONFIRMED",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(
                BookingRecord(
                    id = docId,
                    userId = uid,
                    stationId = station.id,
                    stationName = station.name,
                    locality = station.locality,
                    operator = station.operator,
                    connectorType = connectorType.name,
                    slotLabel = slotLabel,
                    estimatedKwh = estimatedKwh,
                    pricePerKwh = pricePerKwh,
                    totalCostInr = total,
                    upiRef = upiRef,
                    invoiceNumber = invoiceNo,
                    demoPayment = true,
                    status = "CONFIRMED",
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun cancelBooking(bookingId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("bookings").document(bookingId)
        return try {
            docRef.update(
                mapOf(
                    "status" to "CANCELLED",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }
}
