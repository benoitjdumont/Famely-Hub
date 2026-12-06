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
  root.addView(label("FAMILY HUB",12,p.accent,true));root.addView(label("Préférences",28,p.ink,true));root.addView(label("Les réglages sont regroupés par catégorie.",14,p.muted));root.addView(space(18))
  category(root,"Apparence et affichage","Couleurs et identité visuelle",AppearanceActivity::class.java)
  category(root,"Calendrier et météo","Sources de calendrier et prévisions",SyncActivity::class.java,"calendar")
  category(root,"Synchronisation et données","Synchronisation locale entre appareils",SyncActivity::class.java,"sync")
  category(root,"Importation","Ajouter des événements depuis un texte ou une photo",MagicImportActivity::class.java)
  root.addView(flippHelp(),LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(11)})
  return ScrollView(this).apply{addView(root)}
 }
 private fun category(root:LinearLayout,title:String,desc:String,target:Class<*>,section:String?=null){
  val card=LinearLayout(this).apply{orientation=1;setPadding(dp(15),dp(14),dp(15),dp(14));background=GradientDrawable().apply{setColor(0xFFFFFFFF.toInt());cornerRadius=dp(15).toFloat()};isClickable=true;isFocusable=true;setOnClickListener{startActivity(Intent(this@PreferencesActivity,target).apply{if(section!=null)putExtra("section",section)})}}
  card.addView(label(title,16,p.ink,true));card.addView(label(desc,13,p.muted));card.addView(space(5));card.addView(label("Ouvrir  →",12,p.accent,true))
  root.addView(card,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(11)})
 }
 // Explains how to bring an offer into the grocery list, since a Flipp share carries no product details.
 private fun flippHelp():View{
  val card=LinearLayout(this).apply{orientation=1;setPadding(dp(14),dp(12),dp(14),dp(12));background=android.graphics.drawable.GradientDrawable().apply{setColor(0xFFFFFFFF.toInt());cornerRadius=dp(14).toFloat()}}
  card.addView(label("Importer une offre Flipp",16,p.ink,true))
  card.addView(label("Le partage direct depuis Flipp ne transmet que le texte « Découvrez cette offre… » et un lien. Le nom, le prix et le magasin n'y figurent pas.\n\nPour importer une offre :\n1. Ouvre l'offre dans Flipp et touche « Voir l'article ».\n2. Dans le navigateur, ouvre la page du produit (par exemple walmart.ca).\n3. Partage cette page vers Family Hub.\n4. Vérifie le nom, le magasin et la quantité, puis saisis le prix, qui n'est pas transmis.\n5. Touche « Ajouter ».\n\nLe magasin est rempli automatiquement pour les sites Maxi, Walmart, IGA, Metro, Super C, Provigo et Costco. Rien n'est ajouté sans ta confirmation ; les champs vides restent à remplir.",13,p.muted))
  return card
 }
 private fun label(t:String,s:Int,c:Int,b:Boolean=false)=TextView(this).apply{text=t;textSize=s.toFloat();setTextColor(c);if(b)typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)}
 private fun space(h:Int)=View(this).apply{layoutParams=LinearLayout.LayoutParams(1,dp(h))}
 private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
}
