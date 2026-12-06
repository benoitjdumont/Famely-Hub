package studio.gyrorider.familyhub
import android.content.Context

data class FamilyPalette(val nav:Int,val navInactive:Int,val ink:Int,val muted:Int,val accent:Int,val canvas:Int)

object FamilyAppearance {
 private const val PREFS="family_appearance"
 private const val KEY="palette"

 fun selected(c:Context)=c.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getString(KEY,"slate")?:"slate"
 fun save(c:Context,key:String){c.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putString(KEY,key).apply()}

 fun palette(c:Context):FamilyPalette=when(selected(c)){
  "ocean"->FamilyPalette(0xFF183F55.toInt(),0xFFB9D4DF.toInt(),0xFF183F55.toInt(),0xFF6C818B.toInt(),0xFF4D91A8.toInt(),0xFFF1F7F9.toInt())
  "terracotta"->FamilyPalette(0xFF594238.toInt(),0xFFE6C9B8.toInt(),0xFF594238.toInt(),0xFF89766D.toInt(),0xFFB86F52.toInt(),0xFFFAF4EF.toInt())
  "graphite"->FamilyPalette(0xFF30343B.toInt(),0xFFD0D3D8.toInt(),0xFF30343B.toInt(),0xFF777E88.toInt(),0xFF858D9B.toInt(),0xFFF3F4F6.toInt())
  "lavender"->FamilyPalette(0xFF514568.toInt(),0xFFE0D8ED.toInt(),0xFF514568.toInt(),0xFF837A91.toInt(),0xFF9A83B8.toInt(),0xFFF7F3FA.toInt())
  "sand"->FamilyPalette(0xFF665746.toInt(),0xFFE6D9C6.toInt(),0xFF665746.toInt(),0xFF91816D.toInt(),0xFFB18B60.toInt(),0xFFFAF6EF.toInt())
  "burgundy"->FamilyPalette(0xFF603D49.toInt(),0xFFE8D2D9.toInt(),0xFF603D49.toInt(),0xFF927A83.toInt(),0xFFAA7185.toInt(),0xFFFAF4F6.toInt())
  "sky_pastel"->FamilyPalette(0xFF496B82.toInt(),0xFFDCEBF3.toInt(),0xFF38566B.toInt(),0xFF7A8D99.toInt(),0xFF8AB8D0.toInt(),0xFFF3FAFD.toInt())
  "rose_pastel"->FamilyPalette(0xFF765766.toInt(),0xFFF0DCE5.toInt(),0xFF684A59.toInt(),0xFF9B8490.toInt(),0xFFD59BB5.toInt(),0xFFFFF6F9.toInt())
  "lilas_pastel"->FamilyPalette(0xFF62577D.toInt(),0xFFE7E1F2.toInt(),0xFF574C70.toInt(),0xFF8F879E.toInt(),0xFFA99BCB.toInt(),0xFFF8F6FC.toInt())
  "peche_pastel"->FamilyPalette(0xFF805B4C.toInt(),0xFFF5E1D6.toInt(),0xFF705044.toInt(),0xFFA28B80.toInt(),0xFFD9A58D.toInt(),0xFFFFF8F3.toInt())
  else->FamilyPalette(0xFF27364B.toInt(),0xFFCFD8E4.toInt(),0xFF27364B.toInt(),0xFF778391.toInt(),0xFF607F9F.toInt(),0xFFF7F6F2.toInt())
 }
}
