package com.koji.player

import android.app.Activity
import android.app.AlertDialog
import android.app.PictureInPictureParams
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

private data class Entry(val name:String,val url:String,val group:String="عام",val kind:String="live")
@androidx.media3.common.util.UnstableApi
class MainActivity:Activity(){
 private val pool=Executors.newSingleThreadExecutor()
 private val loadLock=java.util.concurrent.atomic.AtomicInteger(0)
 private val data=mutableListOf<Entry>()
 private val prefs by lazy{getSharedPreferences("koji",MODE_PRIVATE)}
 private lateinit var player:ExoPlayer
 private lateinit var video:PlayerView
 private lateinit var videoBox:LinearLayout
 private lateinit var list:LinearLayout
 private lateinit var status:TextView
 private lateinit var count:TextView
 private lateinit var search:EditText
 private var tab="home"
 private var miniMode=false
 private var accent=Color.rgb(45,132,255)
 private var host="";private var user="";private var pass=""
 private val fav=linkedSetOf<String>();private val history=linkedSetOf<String>()
 private val bg=Color.rgb(7,12,24);private val panel=Color.rgb(15,25,44);private val pale=Color.rgb(21,35,59)
 private val white=Color.rgb(242,247,255);private val gray=Color.rgb(151,167,190)
 override fun onCreate(saved:Bundle?){super.onCreate(saved);window.statusBarColor=bg;window.navigationBarColor=bg
  fav.addAll(prefs.getStringSet("fav",emptySet())?:emptySet());history.addAll(prefs.getStringSet("history",emptySet())?:emptySet());accent=prefs.getInt("accent",accent)
  player=ExoPlayer.Builder(this).build().also{ex->ex.addListener(object:androidx.media3.common.Player.Listener{override fun onPlayerError(error:androidx.media3.common.PlaybackException){setStatus("خطأ في التشغيل: "+(error.message?:"تعذر تشغيل الوسائط"));toast("تعذر تشغيل هذا الرابط")}})};screen();prefs.getString("m3u","")?.takeIf{it.isNotBlank()}?.let{loadM3u(it)}
 }
 private fun key(e:Entry):String{val h=host;return if(h.isNotBlank()&&e.url.startsWith(h+"/")&&(e.url.contains("/live/")||e.url.contains("/movie/")||e.url.contains("/series/"))) "xtream:"+e.kind+":"+e.url.substringAfterLast("/") else e.url}
 private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
 private fun shape(c:Int,r:Int=16)=GradientDrawable().apply{setColor(c);cornerRadius=dp(r).toFloat()}
 private fun text(s:String,z:Float=14f,c:Int=white,b:Boolean=false)=TextView(this).apply{text=s;textSize=z;setTextColor(c);gravity=Gravity.CENTER_VERTICAL;if(b)typeface=Typeface.DEFAULT_BOLD}
 private fun gap(w:Int)=View(this).apply{layoutParams=LinearLayout.LayoutParams(dp(w),1)}
 private fun action(s:String,primary:Boolean=false,fn:()->Unit)=text(s,13f,white,true).apply{gravity=Gravity.CENTER;background=shape(if(primary)accent else pale,12);setPadding(dp(13),dp(10),dp(13),dp(10));setOnClickListener{fn()}}
 private fun screen(){
  val sc=ScrollView(this).apply{isFillViewport=true;clipToPadding=false}
  val page=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(14),dp(16),dp(28));setBackgroundColor(bg)}
  val head=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
  val brand=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;layoutParams=LinearLayout.LayoutParams(0,-2,1f)}
  brand.addView(text("KOJI",29f,white,true));brand.addView(text("PLAYER PRO  •  MEDIA CENTER",9f,accent,true))
  head.addView(brand)
  head.addView(action("＋ مصدر جديد",true){sourceDialog()})
  head.addView(gap(7));head.addView(action("⚙"){settings()})
  page.addView(head)
  val intro=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;background=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(Color.rgb(24,67,125),Color.rgb(13,27,49),Color.rgb(16,23,39))).apply{cornerRadius=dp(22).toFloat()};setPadding(dp(18),dp(17),dp(18),dp(17))}
  intro.addView(text("مكتبتك، في مكان واحد",20f,Color.WHITE,true))
  intro.addView(text("شاهد المحتوى من مصادرك الخاصة بسهولة.",12f,Color.rgb(205,219,239)))
  val introActions=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
  introActions.addView(action("▶ تابع المشاهدة",true){history.lastOrNull()?.let{k->data.firstOrNull{key(it)==k}?.let{play(it)} }})
  introActions.addView(gap(8));introActions.addView(text("M3U  •  Xtream",10f,Color.LTGRAY))
  intro.addView(gap(12));intro.addView(introActions)
  page.addView(intro,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(17)})
  val playerCard=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;background=shape(panel,19);setPadding(dp(9),dp(9),dp(9),dp(9));visibility=View.GONE}
  videoBox=playerCard
  video=PlayerView(this).apply{player=this@MainActivity.player;useController=true;resizeMode=AspectRatioFrameLayout.RESIZE_MODE_FIT;setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);setControllerAutoShow(true)}
  videoBox.addView(video,LinearLayout.LayoutParams(-1,dp(210)))
  val playerHeading=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
  playerHeading.addView(text("المشغّل",13f,white,true))
  val playerActionsScroll=HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false;overScrollMode=View.OVER_SCROLL_NEVER}
  val playerActions=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
  playerActions.addView(action("⛶ ملء الشاشة",true){fullScreen()})
  playerActions.addView(gap(6));playerActions.addView(action("سرعة"){playbackSpeed()})
  playerActions.addView(gap(6));playerActions.addView(action("تصغير"){minimize()})
  playerActions.addView(gap(6));playerActions.addView(action("إغلاق"){player.stop();videoBox.visibility=View.GONE;miniMode=false})
  playerActionsScroll.addView(playerActions)
  playerHeading.addView(playerActionsScroll,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(7)})
  videoBox.addView(playerHeading,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(8)})
  page.addView(videoBox,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(13)})
  val sourceTitle=text("مصادرك",15f,white,true)
  page.addView(sourceTitle,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(18)})
  val shortcutsScroll=HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false;overScrollMode=View.OVER_SCROLL_NEVER}
  val shortcuts=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
  shortcuts.addView(action("＋ قائمة M3U",true){m3uDialog()})
  shortcuts.addView(gap(8));shortcuts.addView(action("Xtream Codes"){xtreamDialog()})
  shortcuts.addView(gap(8));shortcuts.addView(action("♡ المفضلة"){select("fav")})
  shortcutsScroll.addView(shortcuts)
  page.addView(shortcutsScroll,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(9)})
  val section=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
  section.addView(text("استكشف المحتوى",18f,white,true).apply{layoutParams=LinearLayout.LayoutParams(0,-2,1f)})
  count=text("0 عنصر",11f,gray);section.addView(count)
  page.addView(section,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(22)})
  val navScroll=HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false;overScrollMode=View.OVER_SCROLL_NEVER}
  val nav=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
  listOf("الرئيسية" to "home","مباشر" to "live","أفلام" to "movie","مسلسلات" to "series","المفضلة" to "fav","السجل" to "history").forEach{p->
   nav.addView(action(p.first,p.second==tab){select(p.second)}.apply{layoutParams=LinearLayout.LayoutParams(-2,-2).apply{marginEnd=dp(7)}})
  }
  navScroll.addView(nav);page.addView(navScroll,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(11)})
  search=EditText(this).apply{
   hint="⌕  ابحث عن قناة أو فيلم أو مسلسل";textSize=13f;setTextColor(white);setHintTextColor(gray);setSingleLine(true)
   background=shape(pale,13);setPadding(dp(14),dp(3),dp(14),dp(3));imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
   addTextChangedListener(object:android.text.TextWatcher{
    override fun beforeTextChanged(s:CharSequence?,st:Int,c:Int,a:Int){}
    override fun onTextChanged(s:CharSequence?,st:Int,b:Int,c:Int){render()}
    override fun afterTextChanged(e:android.text.Editable?){}
   })
  }
  page.addView(search,LinearLayout.LayoutParams(-1,dp(48)).apply{topMargin=dp(11)})
  status=text("أضف مصدراً لعرض المحتوى هنا.",11f,gray).apply{setPadding(dp(3),dp(8),dp(3),dp(5))}
  page.addView(status)
  list=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
  page.addView(list)
  sc.addView(page);setContentView(sc);render()
 }
 private fun select(k:String){tab=k;render();status.text=when(k){"live"->"القنوات المباشرة";"movie"->"الأفلام";"series"->"المسلسلات";"fav"->"المفضلة";"history"->"آخر المشاهدات";else->"كل المحتوى"}}
 private fun render(){
  if(!::list.isInitialized)return
  list.removeAllViews()
  val q=if(::search.isInitialized)search.text.toString().trim() else ""
  val rows=data.filter{e->
   (when(tab){"live"->e.kind=="live";"movie"->e.kind=="movie";"series"->e.kind=="series";"fav"->fav.contains(key(e));"history"->history.contains(key(e));else->true}) &&
   (q.isBlank()||e.name.contains(q,true)||e.group.contains(q,true))
  }
  count.text=rows.size.toString()+" عنصر"
  if(rows.isEmpty()){
   val empty=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;background=shape(panel,17);setPadding(dp(16),dp(17),dp(16),dp(17))}
   empty.addView(text(if(data.isEmpty())"المكتبة فارغة حالياً" else "ما لقيناش نتائج",15f,white,true))
   empty.addView(text(if(data.isEmpty())"أضف قائمة M3U أو اتصل بسيرفر Xtream تملك حق الوصول إليه." else "جرّب كلمة بحث أخرى أو بدّل التصنيف.",11f,gray))
   list.addView(empty,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(7)})
   return
  }
  rows.forEach{e->
   val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;background=shape(panel,15);setPadding(dp(11),dp(10),dp(10),dp(10));isClickable=true;isFocusable=true}
   val symbol=when(e.kind){"movie"->"▣";"series"->"▤";else->"▶"}
   row.addView(text(symbol,21f,accent,true).apply{gravity=Gravity.CENTER;background=shape(pale,12);layoutParams=LinearLayout.LayoutParams(dp(45),dp(45))})
   val info=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;layoutParams=LinearLayout.LayoutParams(0,-2,1f);setPadding(dp(10),0,dp(5),0)}
   info.addView(text(e.name,13f,white,true).apply{maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END})
   info.addView(text(e.group,10f,gray).apply{maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END})
   row.addView(info)
   row.addView(action(if(fav.contains(key(e)))"♥" else "♡"){if(fav.contains(key(e)))fav.remove(key(e))else fav.add(key(e));prefs.edit().putStringSet("fav",fav).apply();render()})
   row.addView(gap(6))
   row.addView(action(if(e.kind=="series")"الحلقات" else "تشغيل",true){if(e.kind=="series")seriesDialog(e)else play(e)})
   row.setOnClickListener{if(e.kind=="series")seriesDialog(e)else play(e)}
   list.addView(row,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(7)})
  }
 }
 private fun play(e:Entry){try{
  if(e.url.startsWith("series:")){toast("اختر حلقة من المسلسل أولاً");return}
  val uri=android.net.Uri.parse(e.url)
  if(uri.scheme !in listOf("http","https")||uri.host.isNullOrBlank()){toast("رابط التشغيل غير صالح");return}
  player.setMediaItem(MediaItem.fromUri(uri));player.prepare();player.playWhenReady=true;miniMode=false;video.layoutParams.height=dp(210);videoBox.visibility=View.VISIBLE
  history.remove(key(e));history.add(key(e));while(history.size>60)history.remove(history.first());prefs.edit().putStringSet("history",history).apply();status.text="يتم تشغيل: "+e.name
 }catch(x:Exception){setStatus("تعذر التشغيل: "+(x.message?:"رابط غير صالح"));toast("تعذر تشغيل الرابط")}}
 private fun minimize(){
  if(!::video.isInitialized||!player.isPlaying){toast("شغّل محتوى أولاً");return}
  if(Build.VERSION.SDK_INT>=26){
   try{enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16,9)).build())}
   catch(_:Exception){setMiniPlayer(true)}
  }else{
   setMiniPlayer(!miniMode)
   toast(if(miniMode)"تم تصغير المشغّل داخل التطبيق" else "تم تكبير المشغّل")
  }
 }
 private fun setMiniPlayer(mini:Boolean){
  miniMode=mini
  val params=video.layoutParams
  params.height=dp(if(mini)112 else 210)
  video.layoutParams=params
  video.requestLayout()
 }
 private fun playbackSpeed(){
  val speeds=floatArrayOf(0.5f,0.75f,1f,1.25f,1.5f,2f)
  val labels=arrayOf("0.5×","0.75×","1× عادي","1.25×","1.5×","2×")
  AlertDialog.Builder(this).setTitle("سرعة التشغيل").setItems(labels){_,i->player.setPlaybackSpeed(speeds[i])}.show()
 }
 private fun fullScreen(){
  val dialog=android.app.Dialog(this,android.R.style.Theme_Black_NoTitleBar_Fullscreen)
  val full=PlayerView(this).apply{
   player=this@MainActivity.player
   useController=true
   resizeMode=AspectRatioFrameLayout.RESIZE_MODE_FIT
   setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
  }
  val root=FrameLayout(this).apply{setBackgroundColor(Color.BLACK);addView(full,FrameLayout.LayoutParams(-1,-1))}
  dialog.setContentView(root)
  dialog.window?.setLayout(-1,-1)
  dialog.window?.decorView?.systemUiVisibility=(View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
  dialog.setOnDismissListener{(full.parent as? android.view.ViewGroup)?.removeView(full)}
  dialog.show()
  dialog.window?.setLayout(-1,-1)
 }
 override fun onUserLeaveHint(){super.onUserLeaveHint();if(Build.VERSION.SDK_INT>=26&&player.isPlaying&&!isInPictureInPictureMode)minimize()}
 private fun sourceDialog(){AlertDialog.Builder(this).setTitle("إضافة مصدر").setItems(arrayOf("قائمة M3U / M3U8","Xtream Codes")){_,i->if(i==0)m3uDialog()else xtreamDialog()}.show()}
 private fun m3uDialog(){val input=EditText(this).apply{hint="رابط قائمة M3U";setText(prefs.getString("m3u",""));setTextColor(white)}
  AlertDialog.Builder(this).setTitle("إضافة قائمة M3U").setMessage("استعمل قائمة تملك حق الوصول إليها.").setView(input).setNegativeButton("إلغاء",null).setPositiveButton("تحميل"){_,_->val u=input.text.toString().trim();if(u.isNotEmpty()){prefs.edit().putString("m3u",u).apply();loadM3u(u)}}.show()}
 private fun xtreamDialog(){val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(18),dp(5),dp(18),0)}
  val h=edit("رابط السيرفر");val u=edit("اسم المستخدم");val p=edit("كلمة المرور").apply{inputType=129};box.addView(h);box.addView(u);box.addView(p)
  AlertDialog.Builder(this).setTitle("Xtream Codes").setMessage("بيانات الدخول تبقى في الذاكرة أثناء الجلسة فقط.").setView(box).setNegativeButton("إلغاء",null).setPositiveButton("اتصال"){_,_->loadXtream(h.text.toString().trim(),u.text.toString().trim(),p.text.toString())}.show()}
 private fun edit(h:String)=EditText(this).apply{hint=h;setTextColor(white);setHintTextColor(gray);setSingleLine(true);background=shape(pale,10);setPadding(dp(12),dp(5),dp(12),dp(5));layoutParams=LinearLayout.LayoutParams(-1,dp(46)).apply{bottomMargin=dp(8)}}
 private fun loadM3u(url:String){
  val clean=url.trim();if(!validHttpUrl(clean)){toast("أدخل رابط HTTP أو HTTPS صحيحاً");return}
  val generation=loadLock.incrementAndGet();setStatus("جارٍ تحميل القائمة...")
  pool.execute{try{val parsed=parse(getText(clean),clean);runOnUiThread{if(generation!=loadLock.get())return@runOnUiThread
   if(parsed.isEmpty()){status.text="القائمة فارغة أو تنسيقها غير مدعوم";toast("لم نعثر على عناصر قابلة للقراءة");return@runOnUiThread}
   data.clear();data.addAll(parsed);tab="home";render();status.text="تم تحميل "+parsed.size+" عنصر";toast("تم تحميل "+parsed.size+" عنصر")
  }}catch(e:Exception){if(generation==loadLock.get())setStatus("تعذر التحميل: "+(e.message?:"تحقق من الرابط والاتصال"))}}
 }
 private fun loadXtream(h:String,u0:String,p0:String){if(h.isBlank()||u0.isBlank()||p0.isBlank()){toast("أكمل بيانات السيرفر");return};val clean=h.trim().trimEnd('/')
  if(!validHttpUrl(clean)){toast("رابط السيرفر غير صالح، استعمل HTTP أو HTTPS");return}
  val generation=loadLock.incrementAndGet();setStatus("جارٍ الاتصال بسيرفر Xtream...")
  pool.execute{try{val base=clean;val u=encode(u0);val p=encode(p0);val api=base+"/player_api.php?username="+u+"&password="+p;val result=mutableListOf<Entry>()
   val live=JSONArray(getText(api+"&action=get_live_streams"));for(i in 0 until live.length()){val o=live.optJSONObject(i)?:continue;val id=o.optString("stream_id");if(id.isNotBlank())result.add(Entry(o.optString("name","قناة"),base+"/live/"+u+"/"+p+"/"+id+".ts",category(o.optString("category_id")),"live"))}
   try{val movies=JSONArray(getText(api+"&action=get_vod_streams"));for(i in 0 until movies.length()){val o=movies.optJSONObject(i)?:continue;val id=o.optString("stream_id");if(id.isNotBlank())result.add(Entry(o.optString("name","فيلم"),base+"/movie/"+u+"/"+p+"/"+id+"."+o.optString("container_extension","mp4"),category(o.optString("category_id")),"movie"))}}catch(_:Exception){}
   try{val shows=JSONArray(getText(api+"&action=get_series"));for(i in 0 until shows.length()){val o=shows.optJSONObject(i)?:continue;val id=o.optString("series_id");if(id.isNotBlank())result.add(Entry(o.optString("name","مسلسل"),"series:"+id,category(o.optString("category_id")),"series"))}}catch(_:Exception){}
   runOnUiThread{if(generation!=loadLock.get())return@runOnUiThread
    if(result.isEmpty()){status.text="اتصلنا لكن لم نجد محتوى متاحاً";toast("القائمة فارغة أو بيانات الدخول غير صحيحة");return@runOnUiThread}
    data.clear();data.addAll(result);host=base;user=u0;pass=p0;tab="home";render();status.text="تم تحميل "+result.size+" عنصر";toast("تم تحميل محتوى السيرفر")}
  }catch(e:Exception){if(generation==loadLock.get())setStatus("فشل الاتصال: "+(e.message?:"تحقق من الاتصال وبيانات السيرفر"))}}
 }
 private fun seriesDialog(e:Entry){if(host.isBlank()){toast("أعد الاتصال بسيرفر Xtream لعرض الحلقات");return};setStatus("جارٍ تحميل الحلقات...")
  pool.execute{try{val api=host+"/player_api.php?username="+URLEncoder.encode(user,"UTF-8")+"&password="+URLEncoder.encode(pass,"UTF-8")+"&action=get_series_info&series_id="+e.url.substringAfter(":")
   val seasons=org.json.JSONObject(getText(api)).optJSONObject("episodes")?:org.json.JSONObject();val eps=mutableListOf<Pair<String,String>>();val keys=seasons.keys()
   while(keys.hasNext()){val season=keys.next();val arr=seasons.optJSONArray(season)?:continue;for(i in 0 until arr.length()){val ep=arr.optJSONObject(i)?:continue;val id=ep.optString("id");if(id.isNotBlank()){val link=host+"/series/"+URLEncoder.encode(user,"UTF-8")+"/"+URLEncoder.encode(pass,"UTF-8")+"/"+id+"."+ep.optString("container_extension","mp4");eps.add("الموسم "+season+" • "+ep.optString("title","حلقة") to link)}}}
   runOnUiThread{if(eps.isEmpty())toast("ما لقيناش حلقات")else AlertDialog.Builder(this).setTitle(e.name).setItems(eps.map{it.first}.toTypedArray()){_,i->play(Entry(eps[i].first,eps[i].second,e.name,"episode"))}.show()}
  }catch(x:Exception){setStatus("تعذر تحميل الحلقات: "+x.message)}}
 }
 private fun category(id:String)=if(id.isBlank()||id=="null")"عام" else "تصنيف "+id
 private fun parse(raw:String,baseUrl:String):List<Entry>{
  val out=mutableListOf<Entry>()
  val seen=HashSet<String>()
  var name=""
  var group="عام"
  var tvgName=""
  val content=raw.removePrefix("\uFEFF")
  fun attribute(line:String,key:String):String{
   val match=Regex("(?:^|\\s)"+Regex.escape(key)+"\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s]*))",RegexOption.IGNORE_CASE).find(line)
   return match?.let{it.groupValues[1].ifBlank{it.groupValues[2].ifBlank{it.groupValues[3]}}}.orEmpty()
  }
  fun titleAfterComma(line:String):String{
   var quoted=false
   var quote=' '
   for(i in line.indices){
    val ch=line[i]
    if((ch=='\"'||ch=='\'')&&(!quoted||ch==quote)){
     if(quoted){quoted=false;quote=' '}else{quoted=true;quote=ch}
    }else if(ch==','&&!quoted)return line.substring(i+1).trim()
   }
   return ""
  }
  content.lineSequence().forEach{rawLine->
   val line=rawLine.trim()
   if(line.isEmpty())return@forEach
   when{
    line.startsWith("#EXTINF",true)->{
     val commaTitle=titleAfterComma(line)
     tvgName=attribute(line,"tvg-name")
     name=commaTitle.ifBlank{tvgName}.ifBlank{"عنصر"}
     group=attribute(line,"group-title").ifBlank{"عام"}
    }
    line.startsWith("#EXTGRP:",true)->group=line.substringAfter(':').trim().ifBlank{"عام"}
    line.startsWith("#")->Unit
    else->{
     val resolved=try{
      val candidate=if(line.startsWith("//"))"https:"+line else java.net.URI(baseUrl).resolve(line).toString()
      val parsed=java.net.URI(candidate)
      if(parsed.scheme !in listOf("http","https")||parsed.host.isNullOrBlank())"" else parsed.toASCIIString()
     }catch(_:Exception){""}
     if(resolved.isNotBlank()&&seen.add(resolved)){
      val labels=(name+" "+group).lowercase()
      val kind=when{
       listOf("movie","film","vod","أفلام","افلام","فيلم").any{labels.contains(it)}->"movie"
       listOf("series","مسلسل","مسلسلات").any{labels.contains(it)}->"series"
       else->"live"
      }
      out.add(Entry(name.ifBlank{"عنصر"},resolved,group,kind))
     }
     name="";group="عام";tvgName=""
    }
   }
  }
  return out
 }
 private fun validHttpUrl(value:String):Boolean{return try{val u=URL(value);(u.protocol=="http"||u.protocol=="https")&&!u.host.isNullOrBlank()}catch(_:Exception){false}}
 private fun encode(value:String)=URLEncoder.encode(value,"UTF-8").replace("+","%20")
 private fun getText(url:String):String{
  if(!validHttpUrl(url))throw Exception("رابط غير صالح")
  val c=URL(url).openConnection() as HttpURLConnection;c.connectTimeout=12000;c.readTimeout=20000;c.instanceFollowRedirects=true
  c.setRequestProperty("User-Agent","KOJI-PLAYER-PRO/4.0");c.setRequestProperty("Accept","application/json, application/vnd.apple.mpegurl, audio/x-mpegurl, text/plain, */*")
  return try{val code=c.responseCode;if(code !in 200..299)throw Exception("HTTP "+code)
   val out=java.io.ByteArrayOutputStream();val buf=ByteArray(8192);var total=0;val max=12*1024*1024
   c.inputStream.use{input->while(true){val n=input.read(buf);if(n<0)break;total+=n;if(total>max)throw Exception("حجم القائمة أكبر من الحد المسموح");out.write(buf,0,n)}}
   out.toString("UTF-8")
  }finally{c.disconnect()}
 }
 private fun settings(){AlertDialog.Builder(this).setTitle("إعدادات KOJI").setItems(arrayOf("أزرق","بنفسجي","أحمر","أخضر","مسح السجل","مسح المفضلة")){_,i->when(i){0,1,2,3->{accent=when(i){0->Color.rgb(45,132,255);1->Color.rgb(145,91,255);2->Color.rgb(235,67,86);else->Color.rgb(32,184,132)};prefs.edit().putInt("accent",accent).apply();recreate()};4->{history.clear();prefs.edit().remove("history").apply();render()};5->{fav.clear();prefs.edit().remove("fav").apply();render()}}}.show()}
 private fun setStatus(s:String){runOnUiThread{if(::status.isInitialized)status.text=s}}
 private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
 override fun onStop(){if(!(Build.VERSION.SDK_INT>=24&&isInPictureInPictureMode))player.pause();super.onStop()}
 override fun onDestroy(){loadLock.incrementAndGet();player.release();pool.shutdownNow();super.onDestroy()}
}