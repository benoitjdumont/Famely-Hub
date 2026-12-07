package studio.gyrorider.familyhub
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
class PreferencesActivity:AppCompatActivity(){
 private val p get()=FamilyAppearance.palette(this)
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);window.statusBarColor=p.canvas;window.navigationBarColor=p.canvas;setContentView(withRail(this,screen(),"settings"))}
 private fun screen():View{
  val root=LinearLayout(this).apply{orientation=1;setPadding(dp(18),dp(20),dp(18),dp(20));setBackgroundColor(p.canvas)}
  root.addView(label("FAMILY HUB",12,p.accent,true));root.addView(label(getString(R.string.loc_preferences_title),28,p.ink,true));root.addView(label(getString(R.string.loc_preferences_intro),14,p.muted));root.addView(space(18))
  category(root,getString(R.string.loc_language),getString(R.string.loc_language_options),LanguageActivity::class.java)
  category(root,getString(R.string.loc_appearance),getString(R.string.loc_appearance_desc),AppearanceActivity::class.java)
  category(root,getString(R.string.loc_calendar_weather),getString(R.string.loc_calendar_weather_desc),SyncActivity::class.java,"calendar")
  category(root,getString(R.string.loc_sync_data),getString(R.string.loc_sync_data_desc),SyncActivity::class.java,"sync")
  category(root,getString(R.string.loc_import),getString(R.string.loc_import_desc),MagicImportActivity::class.java)
  root.addView(flippHelp(),LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(11)})
  return ScrollView(this).apply{addView(root)}
 }
 private fun category(root:LinearLayout,title:String,desc:String,target:Class<*>,section:String?=null){
  val card=LinearLayout(this).apply{orientation=1;setPadding(dp(15),dp(14),dp(15),dp(14));background=GradientDrawable().apply{setColor(0xFFFFFFFF.toInt());cornerRadius=dp(15).toFloat()};isClickable=true;isFocusable=true;setOnClickListener{startActivity(Intent(this@PreferencesActivity,target).apply{if(section!=null)putExtra("section",section)})}}
  card.addView(label(title,16,p.ink,true));card.addView(label(desc,13,p.muted));card.addView(space(5));card.addView(label(getString(R.string.loc_open),12,p.accent,true))
  root.addView(card,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(11)})
 }
 private fun flippHelp():View{
  val card=LinearLayout(this).apply{orientation=1;setPadding(dp(15),dp(14),dp(15),dp(14));background=GradientDrawable().apply{setColor(0xFFFFFFFF.toInt());cornerRadius=dp(15).toFloat()};isClickable=true;isFocusable=true;setOnClickListener{startActivity(Intent(this@PreferencesActivity,FlippHelpActivity::class.java))}}
  card.addView(label(getString(R.string.loc_flipp_offer),16,p.ink,true))
  card.addView(label(getString(R.string.loc_flipp_offer_desc),13,p.muted))
  card.addView(space(5))
  card.addView(label(getString(R.string.loc_open),12,p.accent,true))
  return card
 }
 private fun label(t:String,s:Int,c:Int,b:Boolean=false)=TextView(this).apply{text=t;textSize=s.toFloat();setTextColor(c);if(b)typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)}
 private fun space(h:Int)=View(this).apply{layoutParams=LinearLayout.LayoutParams(1,dp(h))}
 private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
}