package studio.gyrorider.familyhub
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.util.Calendar
class GroceryActivity:AppCompatActivity(){
 private val p get()=FamilyAppearance.palette(this)
 private lateinit var db:FamilyDatabase;private lateinit var itemsView:LinearLayout
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);db=FamilyDatabase(this);window.statusBarColor=p.canvas;window.navigationBarColor=p.canvas;setContentView(withRail(this,screen(),"groceries"));refresh()}
 override fun onDestroy(){db.close();super.onDestroy()}
 private fun screen():View{
  val root=LinearLayout(this).apply{orientation=1;setPadding(dp(16),dp(18),dp(16),dp(18));setBackgroundColor(p.canvas)}
  root.addView(label("FAMILY HUB",12,p.accent,true));root.addView(label(getString(R.string.loc_grocery_title),27,p.ink,true));root.addView(label(getString(R.string.loc_grocery_subtitle),13,p.muted));root.addView(space(12))
  root.addView(button(getString(R.string.loc_add_item),p.accent,0xFFFFFFFF.toInt()).apply{setOnClickListener{addItem()}})
  root.addView(space(10));itemsView=LinearLayout(this).apply{orientation=1}
  root.addView(ScrollView(this).apply{addView(itemsView)},LinearLayout.LayoutParams(-1,0,1f));return root
 }
 private fun refresh(){
  itemsView.removeAllViews();val items=db.getGroceries()
  if(items.isEmpty())itemsView.addView(label(getString(R.string.loc_no_grocery_items),14,p.muted))
  items.forEach{item->
   val card=LinearLayout(this).apply{orientation=1;setPadding(dp(10),dp(8),dp(10),dp(8));background=rounded(0xFFFFFFFF.toInt())}
   val row=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
   row.addView(CheckBox(this).apply{text=buildString{append(item.name);if(item.quantity.isNotBlank())append(" · ${item.quantity}")};isChecked=item.checked;setTextColor(if(item.checked)p.muted else p.ink);setOnCheckedChangeListener{_,v->db.setGroceryChecked(item.id,v);refresh()}},LinearLayout.LayoutParams(0,-2,1f))
   row.addView(label("⋮",22,p.muted).apply{setPadding(dp(10),dp(5),dp(10),dp(5));setOnClickListener{itemActions(item)}})
   card.addView(row);val detail=listOf(item.store,item.price).filter{it.isNotBlank()}.joinToString(" · ");if(detail.isNotBlank())card.addView(label(detail,12,p.muted))
   val capturePath=db.capturePathOfGrocery(item.id)
   if(capturePath!=null)card.addView(label(getString(R.string.loc_offer_imported_capture),11,p.accent).apply{setOnClickListener{showCapture(item.name,capturePath,item.sourceUrl)}})
   else if(item.sourceUrl.isNotBlank())card.addView(label(getString(R.string.loc_offer_imported),11,p.accent))
   itemsView.addView(card,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(8)})
  }
 }
 private fun itemActions(item:GroceryItem){
  AlertDialog.Builder(this).setTitle(item.name).setItems(arrayOf(getString(R.string.loc_schedule_calendar),getString(R.string.loc_delete))){_,which->
   if(which==0)schedule(item) else AlertDialog.Builder(this).setMessage(getString(R.string.loc_remove_named_item,item.name)).setNegativeButton(getString(R.string.loc_cancel),null).setPositiveButton(getString(R.string.loc_delete)){_,_->deleteItem(item);refresh()}.show()
  }.show()
 }
 // Removes the article and, with it, its saved screenshot on this phone.
 private fun deleteItem(item:GroceryItem){
  val path=db.removeCaptureOfGrocery(item.id)
  if(path!=null)java.io.File(path).delete()
  db.deleteGrocery(item.id)
 }
 // Shows the screenshot an offer was imported from, with its link. Nothing is changed here.
 private fun showCapture(name:String,path:String,sourceUrl:String){
  val image=android.widget.ImageView(this).apply{
   adjustViewBounds=true;scaleType=android.widget.ImageView.ScaleType.FIT_CENTER
   setImageBitmap(android.graphics.BitmapFactory.decodeFile(path,android.graphics.BitmapFactory.Options().apply{inSampleSize=2}))
  }
  val body=LinearLayout(this).apply{orientation=1;setPadding(dp(16),dp(8),dp(16),dp(8))}
  body.addView(image)
  body.addView(space(8))
  body.addView(label(getString(R.string.loc_capture_saved),12,p.muted))
  if(sourceUrl.isNotBlank())body.addView(label(sourceUrl,12,p.muted))
  ScrollView(this).also{it.addView(body)}.let{scroll->
   AlertDialog.Builder(this).setTitle(name).setView(scroll).setPositiveButton(getString(R.string.loc_close),null).show()
  }
 }
 private fun addItem(){
  val form=LinearLayout(this).apply{orientation=1;setPadding(dp(18),dp(8),dp(18),0)}
  val name=field(getString(R.string.loc_item_name));val qty=field(getString(R.string.loc_quantity_optional));val store=field(getString(R.string.loc_store_optional));val price=field(getString(R.string.loc_price_optional))
  listOf(name,qty,store,price).forEach{form.addView(it)}
  AlertDialog.Builder(this).setTitle(getString(R.string.loc_add_to_groceries)).setView(form).setNegativeButton(getString(R.string.loc_cancel),null).setPositiveButton(getString(R.string.loc_add)){_,_->
   val n=name.text.toString().trim();if(n.isBlank())Toast.makeText(this,getString(R.string.loc_enter_item_name),Toast.LENGTH_SHORT).show() else{db.addGrocery(n,qty.text.toString().trim(),store.text.toString().trim(),price.text.toString().trim());refresh()}
  }.show()
 }
 private fun schedule(item:GroceryItem){
  val now=Calendar.getInstance()
  DatePickerDialog(this,{_,y,m,d->
   TimePickerDialog(this,{_,h,min->
    val date=String.format(java.util.Locale.US,"%04d-%02d-%02d",y,m+1,d);val time=String.format(java.util.Locale.US,"%02d:%02d",h,min)
    val detail=listOf(item.quantity,item.store).filter{it.isNotBlank()}.joinToString(" · ")
    val id=db.addEvent(time,getString(R.string.loc_grocery_event_title,item.name),detail.ifBlank{getString(R.string.loc_grocery_event_detail)},"",date)
    Toast.makeText(this,if(id>0)getString(R.string.loc_event_added_date_time,date,time) else getString(R.string.loc_event_add_failed),Toast.LENGTH_LONG).show()
   },now.get(Calendar.HOUR_OF_DAY),now.get(Calendar.MINUTE),true).show()
  },now.get(Calendar.YEAR),now.get(Calendar.MONTH),now.get(Calendar.DAY_OF_MONTH)).show()
 }
 private fun field(h:String)=EditText(this).apply{hint=h;setSingleLine(true)}
 private fun button(t:String,bg:Int,fg:Int)=label(t,14,fg,true).apply{gravity=Gravity.CENTER;setPadding(dp(14),dp(12),dp(14),dp(12));background=rounded(bg);isClickable=true}
 private fun label(t:String,s:Int,c:Int,b:Boolean=false)=TextView(this).apply{text=t;textSize=s.toFloat();setTextColor(c);if(b)typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)}
 private fun rounded(c:Int)=GradientDrawable().apply{setColor(c);cornerRadius=dp(14).toFloat()}
 private fun space(h:Int)=View(this).apply{layoutParams=LinearLayout.LayoutParams(1,dp(h))}
 private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
}
