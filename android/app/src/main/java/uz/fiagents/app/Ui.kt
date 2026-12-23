package uz.fiagents.app

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Brend ranglari (docs/brend.md) va oddiy UI yordamchilari — kutubxonasiz. */
object Ui {
    const val BG = 0xFF0B0F1A.toInt()
    const val GOLD = 0xFFD4AF37.toInt()
    const val TEXT = 0xFFF7F5EF.toInt()
    const val HINT = 0xFF9AA3B5.toInt()
    const val CARD = 0xFF151B2B.toInt()
    const val RED = 0xFFC0392B.toInt()
    const val GREEN = 0xFF27AE60.toInt()

    fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    fun text(ctx: Context, s: String, sp: Float = 16f, color: Int = TEXT, bold: Boolean = false): TextView {
        val t = TextView(ctx)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        t.setTextColor(color)
        t.gravity = Gravity.CENTER
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        return t
    }

    fun button(ctx: Context, s: String, primary: Boolean = true): Button {
        val b = Button(ctx)
        b.text = s
        b.isAllCaps = false
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        b.setTextColor(if (primary) BG else TEXT)
        val bg = GradientDrawable()
        bg.cornerRadius = dp(ctx, 14).toFloat()
        bg.setColor(if (primary) GOLD else CARD)
        b.background = bg
        b.setPadding(dp(ctx, 16), dp(ctx, 12), dp(ctx, 16), dp(ctx, 12))
        return b
    }

    fun round(ctx: Context, s: String, color: Int): TextView {
        val t = TextView(ctx)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
        t.gravity = Gravity.CENTER
        val bg = GradientDrawable()
        bg.shape = GradientDrawable.OVAL
        bg.setColor(color)
        t.background = bg
        t.isClickable = true
        t.isFocusable = true
        return t
    }

    fun lp(ctx: Context, topDp: Int = 12, w: Int = LinearLayout.LayoutParams.MATCH_PARENT): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(w, LinearLayout.LayoutParams.WRAP_CONTENT)
        p.topMargin = dp(ctx, topDp)
        return p
    }

    fun column(ctx: Context): LinearLayout {
        val l = LinearLayout(ctx)
        l.orientation = LinearLayout.VERTICAL
        l.setBackgroundColor(BG)
        l.fitsSystemWindows = true
        l.setPadding(dp(ctx, 24), dp(ctx, 24), dp(ctx, 24), dp(ctx, 24))
        return l
    }
}
