package com.takohelp.takologs.notify

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.takohelp.takologs.R
import com.takohelp.takologs.TakoActivity
import com.takohelp.takologs.TakoApp
import com.takohelp.takologs.core.Images
import com.takohelp.takologs.core.SocialPerson
import com.takohelp.takologs.core.rankContacts
import com.takohelp.takologs.core.tl
import com.takohelp.takologs.ui.hsl
import com.takohelp.takologs.ui.screens.AppIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Contacts en un geste : bloc d'accueil (6), appui long sur l'icône (2), widget (4).
 * Seuls le pseudo et la photo sont montrés, jamais un message. Rien quand TakoApp n'est pas activée ici.
 */
object ContactShortcuts {
    private const val PREFIX = "contact-"

    fun top(app: TakoApp, n: Int): List<SocialPerson> =
        if (!app.account.isSignedIn || !app.chat.enabled.value) emptyList() else rankContacts(app.social.contacts.value.friends, app.chat.threads.value, app.social.pinned.value).take(n)

    /** Suit les contacts, les épingles et les discussions ; regroupe les changements rapprochés. */
    fun connect(app: TakoApp) {
        app.appScope.launch {
            combine(app.social.contacts, app.social.pinned, app.chat.threads, app.chat.enabled, app.account.user) { _, _, _, _, _ -> top(app, 4) }
                .distinctUntilChanged().collectLatest { delay(1_000); refresh(app) }
        }
    }

    suspend fun refresh(app: TakoApp) = withContext(Dispatchers.IO) {
        val people = top(app, 4)
        people.forEach { app.social.photo(it) }
        icons(app, people.take(2))
        ContactsWidget.update(app, people)
    }

    /** Les raccourcis suivent l'icône choisie : ils sont liés à l'entrée active du lanceur. */
    private fun icons(app: TakoApp, people: List<SocialPerson>) {
        runCatching {
            ShortcutManagerCompat.setDynamicShortcuts(app, people.mapIndexed { i, p ->
                ShortcutInfoCompat.Builder(app, PREFIX + p.id).setShortLabel(p.display).setLongLabel(tl("Écrire à ${p.display}", "Message ${p.display}"))
                    .setIcon(IconCompat.createWithBitmap(avatar(app, p, 192))).setRank(i).setIntent(intent(app, p)).setActivity(AppIcons.current(app)).build()
            })
            // Un contact retiré peut rester posé sur l'écran d'accueil : il est désactivé.
            val friends = app.social.contacts.value.friends.map { PREFIX + it.id }.toSet()
            val gone = ShortcutManagerCompat.getShortcuts(app, ShortcutManagerCompat.FLAG_MATCH_PINNED).map { it.id }.filter { it.startsWith(PREFIX) && (it !in friends || !app.chat.enabled.value) }
            if (gone.isNotEmpty()) ShortcutManagerCompat.disableShortcuts(app, gone, tl("Ce contact n’est plus disponible.", "This contact is no longer available."))
        }
    }

    fun intent(ctx: Context, p: SocialPerson): Intent = Intent(Intent.ACTION_VIEW, Uri.parse("takologs://messages?user=${Uri.encode(p.id)}"), ctx, TakoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    /** Même dessin que la pastille de l'app : photo ronde, sinon initiale sur un dégradé tiré de l'identifiant. */
    fun avatar(app: TakoApp, p: SocialPerson, size: Int): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); val r = size / 2f
        val photo = app.social.cachedPhoto(p)?.let { f -> runCatching { Images.decode(f.readBytes(), size) }.getOrNull() }
        if (photo != null) {
            val f = size / minOf(photo.width, photo.height).toFloat()
            val m = Matrix().apply { setScale(f, f); postTranslate((size - photo.width * f) / 2, (size - photo.height * f) / 2) }
            c.drawCircle(r, r, r, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(m) } })
            return out
        }
        val hue = ((p.id.hashCode() % 360) + 360) % 360f
        c.drawCircle(r, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), hsl(hue, 0.52f, 0.60f).toArgb(), hsl(hue, 0.55f, 0.34f).toArgb(), Shader.TileMode.CLAMP) })
        val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = size * 0.44f; typeface = Typeface.DEFAULT_BOLD }
        c.drawText(p.initial, r, r - (t.ascent() + t.descent()) / 2, t)
        return out
    }
}

/** Widget « Contacts TakoApp » : quatre contacts, toucher ouvre la discussion. */
class ContactsWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        val app = ctx.applicationContext as TakoApp
        update(app, ContactShortcuts.top(app, 4))
    }

    companion object {
        private val slots = listOf(
            Triple(R.id.slot1, R.id.photo1, R.id.name1), Triple(R.id.slot2, R.id.photo2, R.id.name2),
            Triple(R.id.slot3, R.id.photo3, R.id.name3), Triple(R.id.slot4, R.id.photo4, R.id.name4),
        )

        fun update(app: TakoApp, people: List<SocialPerson>) {
            val m = AppWidgetManager.getInstance(app) ?: return
            val ids = m.getAppWidgetIds(ComponentName(app, ContactsWidget::class.java))
            if (ids.isNotEmpty()) m.updateAppWidget(ids, views(app, people))
        }

        fun views(app: TakoApp, people: List<SocialPerson>): RemoteViews = RemoteViews(app.packageName, R.layout.widget_contacts).apply {
            slots.forEachIndexed { i, (slot, photo, name) ->
                val p = people.getOrNull(i)
                setViewVisibility(slot, if (p != null) View.VISIBLE else View.GONE)
                if (p == null) return@forEachIndexed
                setImageViewBitmap(photo, ContactShortcuts.avatar(app, p, 144))
                setTextViewText(name, p.display)
                setContentDescription(photo, tl("Écrire à ${p.display}", "Message ${p.display}"))
                setOnClickPendingIntent(slot, PendingIntent.getActivity(app, 8_000 + i, ContactShortcuts.intent(app, p), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            setViewVisibility(R.id.empty, if (people.isEmpty()) View.VISIBLE else View.GONE)
            setTextViewText(R.id.empty, tl("Ajoute des contacts dans TakoApp pour les retrouver ici.", "Add contacts in TakoApp to find them here."))
            setOnClickPendingIntent(R.id.empty, Notifier.deepLink(app, "takologs://messages", 8_010))
        }
    }
}
