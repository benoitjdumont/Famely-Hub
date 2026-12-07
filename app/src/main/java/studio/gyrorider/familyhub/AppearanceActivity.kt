package studio.gyrorider.familyhub
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class AppearanceActivity:AppCompatActivity(){
 private val p get()=FamilyAppearance.palette(this)
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);window.statusBarColor=p.canvas;window.navigationBarColor=p.canvas;setContentView(withRail(this,screen(),"settings"))}
 private fun screen():View{
  val root=LinearLayout(this).apply{orientation=1;setPadding(dp(18),dp(20),dp(18),dp(20));setBackgroundColor(p.canvas)}
  root.addView(label(getString(R.string.loc_preferences_heading),12,p.accent,true))
  root.addView(label(getString(R.string.loc_appearance_title),28,p.ink,true))
  root.addView(label(getString(R.string.loc_choose_colors),14,p.muted))
  root.addView(space(18))
  root.addView(label(getString(R.string.loc_classic_themes),17,p.ink,true))
  root.addView(space(8))
  option(root,getString(R.string.loc_slate_blue),"slate",getString(R.string.loc_slate_blue_desc),0xFF27364B.toInt(),0xFF607F9F.toInt(),0xFFF7F6F2.toInt())
  option(root,getString(R.string.loc_ocean),"ocean",getString(R.string.loc_ocean_desc),0xFF183F55.toInt(),0xFF4D91A8.toInt(),0xFFF1F7F9.toInt())
  option(root,getString(R.string.loc_terracotta),"terracotta",getString(R.string.loc_terracotta_desc),0xFF594238.toInt(),0xFFB86F52.toInt(),0xFFFAF4EF.toInt())
  option(root,getString(R.string.loc_graphite),"graphite",getString(R.string.loc_graphite_desc),0xFF30343B.toInt(),0xFF858D9B.toInt(),0xFFF3F4F6.toInt())
  option(root,getString(R.string.loc_lavender),"lavender",getString(R.string.loc_lavender_desc),0xFF514568.toInt(),0xFF9A83B8.toInt(),0xFFF7F3FA.toInt())
  option(root,getString(R.string.loc_sand),"sand",getString(R.string.loc_sand_desc),0xFF665746.toInt(),0xFFB18B60.toInt(),0xFFFAF6EF.toInt())
  option(root,getString(R.string.loc_burgundy),"burgundy",getString(R.string.loc_burgundy_desc),0xFF603D49.toInt(),0xFFAA7185.toInt(),0xFFFAF4F6.toInt())
  root.addView(space(10))
  root.addView(label(getString(R.string.loc_pastels_heading),17,p.ink,true))
  root.addView(label(getString(R.string.loc_pastels_desc),12,p.muted))
  root.addView(space(8))
  option(root,getString(R.string.loc_pastel_sky),"sky_pastel",getString(R.string.loc_pastel_sky_desc),0xFF496B82.toInt(),0xFF8AB8D0.toInt(),0xFFF3FAFD.toInt())
  option(root,getString(R.string.loc_pastel_rose),"rose_pastel",getString(R.string.loc_pastel_rose_desc),0xFF765766.toInt(),0xFFD59BB5.toInt(),0xFFFFF6F9.toInt())
  option(root,getString(R.string.loc_pastel_lilac),"lilas_pastel",getString(R.string.loc_pastel_lilac_desc),0xFF62577D.toInt(),0xFFA99BCB.toInt(),0xFFF8F6FC.toInt())
  option(root,getString(R.string.loc_pastel_peach),"peche_pastel",getString(R.string.loc_pastel_peach_desc),0xFF805B4C.toInt(),0xFFD9A58D.toInt(),0xFFFFF8F3.toInt())
  return ScrollView(this).apply{addView(root)}
 }
 private fun option(root:LinearLayout,title:String,key:String,desc:String,dark:Int,accent:Int,paper:Int){
  val card=LinearLayout(this).apply{orientation=0;gravity=Gravity.CENTER_VERTICAL;setPadding(dp(12),dp(13),dp(12),dp(13));background=rounded(0xFFFFFFFF.toInt());isClickable=true;isFocusable=true;setOnClickListener{FamilyAppearance.save(this@AppearanceActivity,key);recreate()}}
  card.addView(View(this).apply{background=rounded(dark)},LinearLayout.LayoutParams(dp(20),dp(38)))
  card.addView(View(this).apply{background=rounded(accent)},LinearLayout.LayoutParams(dp(20),dp(38)).apply{marginStart=dp(5)})
  card.addView(View(this).apply{background=rounded(paper);foreground=android.graphics.drawable.GradientDrawable().apply{setColor(android.graphics.Color.TRANSPARENT);setStroke(dp(1),0xFFB9BEC6.toInt());cornerRadius=dp(8).toFloat()}},LinearLayout.LayoutParams(dp(20),dp(38)).apply{marginStart=dp(5)})
  val labels=LinearLayout(this).apply{orientation=1;setPadding(dp(11),0,0,0)}
  labels.addView(label(title,15,p.ink,true))
  labels.addView(label(desc,12,p.muted))
  card.addView(labels,LinearLayout.LayoutParams(0,-2,1f))
  if(FamilyAppearance.selected(this)==key)card.addView(label("✓",20,p.accent,true))
  root.addView(card,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(9)})
 }
 private fun label(t:String,s:Int,c:Int,b:Boolean=false)=TextView(this).apply{text=t;textSize=s.toFloat();setTextColor(c);if(b)typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)}
 private fun rounded(c:Int)=GradientDrawable().apply{setColor(c);cornerRadius=dp(10).toFloat()}
 private fun space(h:Int)=View(this).apply{layoutParams=LinearLayout.LayoutParams(1,dp(h))}
 private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
}
