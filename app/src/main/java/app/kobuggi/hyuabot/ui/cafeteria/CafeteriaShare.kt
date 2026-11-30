package app.kobuggi.hyuabot.ui.cafeteria

import android.content.Context
import android.content.Intent
import app.kobuggi.hyuabot.R

/** 이미 만들어 둔 공유 문구([CafeteriaDisplayLogic.shareText])를 시스템 공유창으로 보낸다. */
fun shareCafeteriaText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.cafeteria_share_title)))
}
