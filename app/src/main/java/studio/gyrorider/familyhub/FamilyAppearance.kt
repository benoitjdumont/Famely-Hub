package studio.gyrorider.familyhub
import android.content.Context
data class FamilyPalette(val nav:Int,val navInactive:Int,val ink:Int,val muted:Int,val accent:Int,val canvas:Int)
object FamilyAppearance {
 private const val PREFS="family_appearance"; private const val KEY="palette"
 fun selected(c:Context)=c.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getString(KEY,"slate")?:"slate"
 fun save(c:Context,key:String){c.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putString(KEY,key).apply()}
 fun palette(c:Context):FamilyPalette=when(selected(c)){
  "ocean"->FamilyPalette(0xFF183F55.toInt(),0xFFB9D4DF.toInt(),0xFF183F55.toInt(),0xFF6C818B.toInt(),0xFF4D91A8.toInt(),0xFFF1F7F9.toInt())
  "terracotta"->FamilyPalette(0xFF594238.toInt(),0xFFE6C9B8.toInt(),0xFF594238.toInt(),0xFF89766D.toInt(),0xFFB86F52.toInt(),0xFFFAF4EF.toInt())
  else->FamilyPalette(0xFF27364B.toInt(),0xFFCFD8E4.toInt(),0xFF27364B.toInt(),0xFF778391.toInt(),0xFF607F9F.toInt(),0xFFF7F6F2.toInt())
 }
}
