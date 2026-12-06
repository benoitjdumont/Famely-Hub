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
  root.addView(label("PRÉFÉRENCES",12,p.accent,true));root.addView(label("Apparence",28,p.ink,true));root.addView(label("Choisis les couleurs de Family Hub.",14,p.muted));root.addView(space(18))
  option(root,"Bleu ardoise","slate","Bleu profond et fond ivoire",0xFF27364B.toInt(),0xFF607F9F.toInt())
  option(root,"Océan","ocean","Bleu marin et bleu clair",0xFF183F55.toInt(),0xFF4D91A8.toInt())
  option(root,"Terre cuite","terracotta","Brun doux et accent terracotta",0xFF594238.toInt(),0xFFB86F52.toInt())
  return ScrollView(this).apply{addView(root)}
 }
 private fun option(root:LinearLayout,title:String,key:String,desc:String,dark:Int,accent:Int){
  val card=LinearLayout(this).apply{orientation=0;gravity=Gravity.CENTER_VERTICAL;setPadding(dp(12),dp(14),dp(12),dp(14));background=rounded(0xFFFFFFFF.toInt());isClickable=true;isFocusable=true;setOnClickListener{FamilyAppearance.save(this@AppearanceActivity,key);recreate()}}
  card.addView(View(this).apply{background=rounded(dark)},LinearLayout.LayoutParams(dp(22),dp(42)))
  card.addView(View(this).apply{background=rounded(accent)},LinearLayout.LayoutParams(dp(22),dp(42)).apply{marginStart=dp(5)})
  val labels=LinearLayout(this).apply{orientation=1;setPadding(dp(10),0,0,0)}
  labels.addView(label(title,15,p.ink,true));labels.addView(label(desc,12,p.muted));card.addView(labels,LinearLayout.LayoutParams(0,-2,1f))
  if(FamilyAppearance.selected(this)==key)card.addView(label("✓",20,p.accent,true))
  root.addView(card,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(10)})
 }
 private fun label(t:String,s:Int,c:Int,b:Boolean=false)=TextView(this).apply{text=t;textSize=s.toFloat();setTextColor(c);if(b)typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)}
 private fun rounded(c:Int)=GradientDrawable().apply{setColor(c);cornerRadius=dp(14).toFloat()}
 private fun space(h:Int)=View(this).apply{layoutParams=LinearLayout.LayoutParams(1,dp(h))}
 private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
}
