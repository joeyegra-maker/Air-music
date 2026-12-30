package com.music.zenith

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import com.music.zenith.data.OwnerMedia

class OwnerLinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = intent?.data?.getQueryParameter("token").orEmpty()
        if (token.isNotBlank()) {
            getSharedPreferences("owner_media", MODE_PRIVATE).edit().putString("token", token).apply()
            OwnerMedia.token = token
            Toast.makeText(this, "APK terhubung", Toast.LENGTH_SHORT).show()
        }
        finish()
    }
}