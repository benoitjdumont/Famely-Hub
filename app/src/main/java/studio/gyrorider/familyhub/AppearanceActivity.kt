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
  root.addView(label("PRÉFÉRENCES",12,p.accent,true))
  root.addView(label("Apparence",28,p.ink,true))
  root.addView(label("Choisis les couleurs de Family Hub.",14,p.muted))
  root.addView(space(18))
  root.addView(label("Thèmes",17,p.ink,true))
  root.addView(label("Le changement s’applique à l’ensemble de l’interface.",12,p.muted))
  root.addView(space(12))
  option(root,"Bleu ardoise","slate","Classique, profond et équilibré",0xFF27364B.toInt(),0xFF607F9F.toInt(),0xFFF7F6F2.toInt())
  option(root,"Océan","ocean","Bleu marin et ambiance lumineuse",0xFF183F55.toInt(),0xFF4D91A8.toInt(),0xFFF1F7F9.toInt())
  option(root,"Terre cuite","terracotta","Chaleureux, naturel et doux",0xFF594238.toInt(),0xFFB86F52.toInt(),0xFFFAF4EF.toInt())
  option(root,"Graphite","graphite","Sobre, moderne et minimaliste",0xFF30343B.toInt(),0xFF858D9B.toInt(),0xFFF3F4F6.toInt())
  option(root,"Lavande","lavender","Violet doux et fond légèrement mauve",0xFF514568.toInt(),0xFF9A83B8.toInt(),0xFFF7F3FA.toInt())
  option(root,"Sable","sand","Tons beige, pierre et caramel",0xFF665746.toInt(),0xFFB18B60.toInt(),0xFFFAF6EF.toInt())
  option(root,"Bordeaux","burgundy","Prune rosé et fond poudré",0xFF603D49.toInt(),0xFFAA7185.toInt(),0xFFFAF4F6.toInt())
  return ScrollView(this).apply{addView(root)}
 }
 private fun option(root:LinearLayout,title:String,key:String,desc:String,dark:Int,accent:Int,background:Int){
  val card=LinearLayout(this).apply{orientation=0;gravity=Gravity.CENTER_VERTICAL;setPadding(dp(12),dp(13),dp(12),dp(13));background=rounded(0xFFFFFFFF.toInt());isClickable=true;isFocusable=true;setOnClickListener{FamilyAppearance.save(this@AppearanceActivity,key);recreate()}}
  card.addView(View(this).apply{background=rounded(dark)},LinearLayout.LayoutParams(dp(20),dp(38)))
  card.addView(View(this).apply{background=rounded(accent)},LinearLayout.LayoutParams(dp(20),dp(38)).apply{marginStart=dp(5)})
  card.addView(View(this).apply{background=rounded(background);foreground=android.graphics.drawable.GradientDrawable().apply{setColor(android.graphics.Color.TRANSPARENT);setStroke(dp(1),0xFFB9BEC6.toInt());cornerRadius=dp(8).toFloat()}},LinearLayout.LayoutParams(dp(20),dp(38)).apply{marginStart=dp(5)})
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
