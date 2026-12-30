package studio.pocket

import androidx.compose.ui.graphics.Color
import org.junit.Test

class ThemeTest {
    @Test fun paletteContrast() {
        fun rgb(value:Long)=Color(0xff000000L or value)
        check(themes.map { it.name }.distinct().size==12)
        for(theme in themes) {
            check(readable(rgb(theme.accent),rgb(theme.surface))) { theme.name }
            check(readable(rgb(theme.accent),rgb(theme.base))) { theme.name }
        }
        check(!readable(Color.Gray,Color.Gray))
    }
}
