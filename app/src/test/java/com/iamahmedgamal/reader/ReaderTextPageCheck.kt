package com.iamahmedgamal.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iamahmedgamal.reader.pager.PageLayout
import com.iamahmedgamal.reader.ui.Palette
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Real native View render: generated text uses theme ink and matches the page layout's direction. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31])
class ReaderTextPageCheck {
    private fun render(text: String, rtl: Boolean, scheme: androidx.compose.material3.ColorScheme): Bitmap {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val page = PageLayout.paginate(text, PageLayout.Spec(548f, 32f, 4, rtl)) { it.length * 12f }.single()
        val v = TextPageView(ctx)
        v.show(page, 1, emptyList(), 1f, 1f, rtl, scheme.onSurface.toArgb(),
            scheme.onSurfaceVariant.toArgb(), scheme.primary.toArgb())
        v.layout(0, 0, 600, 300)
        return Bitmap.createBitmap(600, 300, Bitmap.Config.ARGB_8888).apply {
            eraseColor(scheme.surface.toArgb())
            v.draw(Canvas(this))
        }
    }

    @Test fun darkAndAmoledEnglishInkStartsAtLeft() {
        for (scheme in listOf(Palette.dark(), Palette.dark(true))) {
            val b = render("Harbour", false, scheme)
            try {
                val ink = scheme.onSurface.toArgb()
                assertTrue("left edge has real theme ink", (0 until 180).any { x -> (10 until 90).any { y -> b.getPixel(x,y) == ink } })
                assertTrue("right edge is clear for English", (420 until 600).all { x -> (10 until 90).all { y -> b.getPixel(x,y) != ink } })
            } finally { b.recycle() }
        }
    }

    @Test fun arabicInkStartsAtRightAcrossThemes() {
        for (scheme in listOf(Palette.light(), Palette.dark(), Palette.dark(true))) {
            val b = render("كتاب", true, scheme)
            try {
                val ink = scheme.onSurface.toArgb()
                assertTrue("right edge has real theme ink", (420 until 600).any { x -> (10 until 90).any { y -> b.getPixel(x,y) == ink } })
                assertTrue("left edge is clear for Arabic", (0 until 180).all { x -> (10 until 90).all { y -> b.getPixel(x,y) != ink } })
            } finally { b.recycle() }
        }
    }
}
