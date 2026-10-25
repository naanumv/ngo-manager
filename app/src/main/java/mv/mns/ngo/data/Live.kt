package mv.mns.ngo.data

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

/**
 * Live screens: every screen watches what it shows, and the database sends each change the moment
 * someone saves it, so nobody has to leave and come back to see it. The app does not keep asking:
 * one connection stays open while the screen is open and closes when it is left.
 *
 * Only what the server confirms is shown, never the phone's own copy alone, so being offline is
 * never mistaken for "nothing there" (the same promise as reading from the server each time).
 * With no answer from the server after [OFFLINE_AFTER_MS], the screen says there is no internet;
 * it keeps watching and shows the information by itself once the connection is back.
 */
const val OFFLINE_AFTER_MS = 10_000L

fun <T> Query.watch(read: (QuerySnapshot) -> T): Flow<Result<T>> = callbackFlow {
    var answered = false
    val registration = addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        when {
            // The database stops watching after an error (for example access taken away); the
            // screen says so, and Try again starts watching afresh.
            error != null -> trySend(Result.failure(error))
            // A save still on its way is shown once the server has it, so nothing appears half
            // done (for example without its date).
            snapshot == null || snapshot.metadata.isFromCache || snapshot.metadata.hasPendingWrites() -> Unit
            else -> { answered = true; trySend(runCatching { read(snapshot) }) }
        }
    }
    launch { delay(OFFLINE_AFTER_MS); if (!answered) trySend(Result.failure(offline())) }
    awaitClose { registration.remove() }
}

fun <T> DocumentReference.watch(read: (DocumentSnapshot) -> T): Flow<Result<T>> = callbackFlow {
    var answered = false
    val registration = addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        when {
            error != null -> trySend(Result.failure(error))
            // A save still on its way is shown once the server has it, so nothing appears half
            // done (for example without its date).
            snapshot == null || snapshot.metadata.isFromCache || snapshot.metadata.hasPendingWrites() -> Unit
            else -> { answered = true; trySend(runCatching { read(snapshot) }) }
        }
    }
    launch { delay(OFFLINE_AFTER_MS); if (!answered) trySend(Result.failure(offline())) }
    awaitClose { registration.remove() }
}

private fun offline() = FirebaseFirestoreException("No answer from the server", FirebaseFirestoreException.Code.UNAVAILABLE)
