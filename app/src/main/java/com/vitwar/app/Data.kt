package com.vitwar.app

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class Cat(val id: String, val ar: String, val img: String, val order: Int)
data class Size(val k: String, val label: String, val price: Int)
data class Item(
    val id: String, val cat: String, val ar: String, val desc: String, val img: String,
    val sizes: List<Size>, val order: Int, val available: Boolean
)
data class Branch(val id: String, val ar: String, val address: String, val phone: String, val order: Int)
data class Extra(val n: String, val p: Int, val g: String)
data class Settings(val instapay: String = "", val vodafone: String = "", val extras: List<Extra> = emptyList())
data class Line(
    val itemId: String, val name: String, val size: String, val sizeLabel: String,
    val extras: List<Extra>, val qty: Int, val unit: Int
) {
    val total: Int get() = unit * qty
}

object Repo {
    val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    const val ASSETS = "https://vitwar.pages.dev/assets/"

    fun img(file: String): String =
        if (file.startsWith("http")) file else ASSETS + file

    private fun col(path: String, order: String? = null): Flow<List<Map<String, Any?>>> = callbackFlow {
        var q: Query = db.collection(path)
        if (order != null) q = q.orderBy(order)
        val reg = q.addSnapshotListener { snap, _ ->
            if (snap != null) trySend(snap.documents.map { (it.data ?: emptyMap()) + ("id" to it.id) })
        }
        awaitClose { reg.remove() }
    }

    fun cats(): Flow<List<Cat>> = flowMap(col("vitwar_cats", "order")) { d ->
        Cat(d.s("id"), d.s("ar"), d.s("img"), d.i("order"))
    }

    fun items(): Flow<List<Item>> = flowMap(col("vitwar_menu", "order")) { d ->
        Item(
            d.s("id"), d.s("cat"), d.s("ar"), d.s("desc"), d.s("img"),
            (d["sizes"] as? List<*>)?.mapNotNull { raw ->
                val m = raw as? Map<*, *> ?: return@mapNotNull null
                Size(m["k"] as? String ?: "S", m["label"] as? String ?: "", (m["price"] as? Number)?.toInt() ?: 0)
            } ?: emptyList(),
            d.i("order"), d["available"] as? Boolean ?: true
        )
    }

    fun branches(): Flow<List<Branch>> = flowMap(col("vitwar_branches", "order")) { d ->
        Branch(d.s("id"), d.s("ar"), d.s("address"), d.s("phone"), d.i("order"))
    }

    fun settings(): Flow<Settings> = callbackFlow {
        val reg = db.collection("vitwar_settings").document("app").addSnapshotListener { snap, _ ->
            val d = snap?.data ?: return@addSnapshotListener
            val ex = (d["extras"] as? List<*>)?.mapNotNull { raw ->
                val m = raw as? Map<*, *> ?: return@mapNotNull null
                Extra(m["n"] as? String ?: "", (m["p"] as? Number)?.toInt() ?: 0, m["g"] as? String ?: "أخرى")
            } ?: emptyList()
            trySend(Settings(d["instapay"] as? String ?: "", d["vodafone"] as? String ?: "", ex))
        }
        awaitClose { reg.remove() }
    }

    private fun <T> flowMap(src: Flow<List<Map<String, Any?>>>, f: (Map<String, Any?>) -> T): Flow<List<T>> =
        src.map { list: List<Map<String, Any?>> -> list.map(f) }

    private fun Map<String, Any?>.s(k: String) = this[k] as? String ?: ""
    private fun Map<String, Any?>.i(k: String) = (this[k] as? Number)?.toInt() ?: 0

    suspend fun signIn() {
        if (auth.currentUser == null) auth.signInAnonymously().await()
    }

    suspend fun nextNumber(): Long {
        val ref = db.collection("vitwar_counters").document("orders")
        return db.runTransaction { tx ->
            val snap = tx.get(ref)
            val cur = snap.getLong("next") ?: 1001L
            tx.set(ref, mapOf("next" to cur + 1))
            cur
        }.await()
    }

    suspend fun placeOrder(
        branch: Branch, type: String, name: String, phone: String, address: String, note: String,
        lines: List<Line>, payment: String, proof: String?
    ): Pair<String, Long> {
        signIn()
        val uid = auth.currentUser!!.uid
        val num = nextNumber()
        val payload = mapOf(
            "num" to num,
            "branchId" to branch.id,
            "branchName" to branch.ar,
            "type" to type,
            "customer" to mapOf("name" to name, "phone" to phone, "address" to address, "note" to note, "cafe" to ""),
            "items" to lines.map {
                mapOf(
                    "id" to it.itemId, "name" to it.name, "size" to it.size, "sizeLabel" to it.sizeLabel,
                    "choices" to emptyList<String>(), "extras" to it.extras.map { e -> e.n },
                    "qty" to it.qty, "unit" to it.unit, "line" to it.total
                )
            },
            "subtotal" to lines.sumOf { it.total },
            "total" to lines.sumOf { it.total },
            "payment" to payment,
            "proof" to proof,
            "status" to "new",
            "seen" to false,
            "customerUid" to uid,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
            "history" to listOf(mapOf("status" to "new", "at" to System.currentTimeMillis()))
        )
        val ref = db.collection("vitwar_orders").add(payload).await()
        return ref.id to num
    }

    fun orderFlow(id: String): Flow<Map<String, Any?>> = callbackFlow {
        val reg = db.collection("vitwar_orders").document(id).addSnapshotListener { snap, _ ->
            val d = snap?.data ?: return@addSnapshotListener
            trySend(d + ("id" to snap.id))
        }
        awaitClose { reg.remove() }
    }

    fun chatFlow(uid: String): Flow<List<Map<String, Any?>>> = callbackFlow {
        val reg = db.collection("vitwar_chats").document(uid).collection("messages")
            .orderBy("at").limitToLast(200)
            .addSnapshotListener { snap, _ ->
                if (snap != null) trySend(snap.documents.map { (it.data ?: emptyMap()) + ("id" to it.id) })
            }
        awaitClose { reg.remove() }
    }

    suspend fun sendChat(uid: String, name: String, phone: String, text: String) {
        db.collection("vitwar_chats").document(uid)
            .set(mapOf("name" to name, "phone" to phone, "updatedAt" to FieldValue.serverTimestamp()), com.google.firebase.firestore.SetOptions.merge())
            .await()
        db.collection("vitwar_chats").document(uid).collection("messages")
            .add(mapOf("from" to "customer", "text" to text, "at" to System.currentTimeMillis(), "uid" to uid))
            .await()
    }
}
