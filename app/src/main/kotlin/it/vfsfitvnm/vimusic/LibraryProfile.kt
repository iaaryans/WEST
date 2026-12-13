package it.vfsfitvnm.vimusic

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import java.util.UUID

internal object LibraryProfile {
    private fun index(context: Context) = context.getSharedPreferences("west-profiles", 0)
    var suffix = ""
        private set

    fun load(context: Context) {
        suffix = index(context).getString("current", "").orEmpty()
    }

    fun select(context: Context, id: String?) {
        val index = index(context)
        val original = index.getString("original", null)
            ?: context.getSharedPreferences("west-cloud", 0).getString("owner", null)
            ?: id
        val next = when (id) {
            null -> "-guest"
            original -> ""
            else -> "-" + UUID.nameUUIDFromBytes(id.toByteArray())
        }
        check(index.edit().putString("original", original).putString("current",next).commit())
        if (id != null) {
            check(context.getSharedPreferences("west-cloud$next",0).edit()
                .putString("owner",id).putString("active",id).commit())
        }
        if (suffix == next) {
            WestSync.resume(context)
            return
        }
        // Room and the playback service hold process-wide references to the old account.
        context.startActivity(Intent(context, LibraryRestart::class.java)
            .putExtra("previous",android.os.Process.myPid())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    }
}

class LibraryRestart : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val previous = intent.getIntExtra("previous",-1)
        if (previous > 0 && previous != android.os.Process.myPid()) {
            android.os.Process.killProcess(previous)
        }
        window.decorView.postDelayed({
            startActivity(Intent(this,MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            finish()
        }, 450)
    }
}
