package com.family.remotewave

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Build
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

class MainActivity : Activity() {
 companion object { private var runtime: GeckoRuntime? = null }
 private lateinit var session: GeckoSession
 private lateinit var gecko: GeckoView
 private lateinit var pointer: PointerView
 private lateinit var loading: ProgressBar
 private lateinit var root: FrameLayout
 private lateinit var browser: FrameLayout
 private lateinit var home: ScrollView
 private val prefs by lazy { getSharedPreferences("browser",MODE_PRIVATE) }
 private var current=""; private var title=""; private var canBack=false; private var canForward=false
 private var loaded=false
 private var showingHome=true; private var fullscreen=false; private var editing=false; private var started=false
 private var popup: AlertDialog?=null
 private var server: RemoteServer?=null
 private var remoteEnabled=false
 private var desktop=true
 private lateinit var connectivity: ConnectivityManager
 private val networkCallback=object:ConnectivityManager.NetworkCallback() {
  override fun onLost(network:Network) { runOnUiThread { networkChanged() } }
  override fun onAvailable(network:Network) { runOnUiThread { networkChanged() } }
  override fun onLinkPropertiesChanged(network:Network, properties:android.net.LinkProperties) { runOnUiThread { networkChanged() } }
 }
 private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
 private fun toast(text:String)=Toast.makeText(this,text,Toast.LENGTH_LONG).show()
 private fun column()=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(40),dp(24),dp(40),dp(24)) }
 private fun text(value:String)=TextView(this).apply { text=value; textSize=20f; setTextColor(Color.WHITE); setPadding(dp(8),dp(8),dp(8),dp(8)) }
 private fun button(value:String, action:()->Unit)=Button(this).apply {
  id=View.generateViewId(); text=value; textSize=20f; isFocusable=true; setTextColor(Color.WHITE)
  setOnFocusChangeListener { v, focused -> v.setBackgroundColor(if(focused)0xFFFFC93C.toInt() else 0xFF263441.toInt()); (v as Button).setTextColor(if(focused)Color.BLACK else Color.WHITE) }
  setBackgroundColor(0xFF263441.toInt()); setOnClickListener { action() }
 }
 private fun chain(layout:LinearLayout) {
  val views=(0 until layout.childCount).map { layout.getChildAt(it) }.filter { it.isFocusable }
  views.forEachIndexed { i,v -> v.nextFocusUpId=views[(i-1+views.size)%views.size].id; v.nextFocusDownId=views[(i+1)%views.size].id }
 }
 override fun onCreate(state:Bundle?) {
  super.onCreate(state)
  window.decorView.systemUiVisibility=View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
  root=FrameLayout(this); setContentView(root)
  connectivity=getSystemService(ConnectivityManager::class.java)
  try {
   if(runtime==null) runtime=GeckoRuntime.create(applicationContext)
   session=GeckoSession(GeckoSessionSettings.Builder().userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_DESKTOP).viewportMode(GeckoSessionSettings.VIEWPORT_MODE_DESKTOP).suspendMediaWhenInactive(true).build())
   gecko=object:GeckoView(this) { override fun onKeyPreIme(keyCode:Int,event:KeyEvent):Boolean { if(keyCode==KeyEvent.KEYCODE_BACK && event.action==KeyEvent.ACTION_UP)editing=false; return super.onKeyPreIme(keyCode,event) } }; gecko.setSession(session)
   browser=FrameLayout(this); browser.addView(gecko,FrameLayout.LayoutParams(-1,-1))
   pointer=PointerView(this,session) { toolbar() }; browser.addView(pointer,FrameLayout.LayoutParams(-1,-1)); loading=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply { visibility=View.GONE };browser.addView(loading,FrameLayout.LayoutParams(-1,dp(4),Gravity.TOP)); root.addView(browser)
   delegates(); session.open(runtime!!)
   current=state?.getString("url") ?: ""
   home=ScrollView(this); root.addView(home,FrameLayout.LayoutParams(-1,-1)); showHome()
   connectivity.registerDefaultNetworkCallback(networkCallback)
   if(Build.VERSION.SDK_INT>=33) onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT) { back() }
  } catch(e:Exception) { root.removeAllViews(); root.addView(text("浏览器内核启动失败：${e.javaClass.simpleName}\n请检查系统版本和CPU架构。")) }
 }
 private fun delegates() {
  session.navigationDelegate=object:GeckoSession.NavigationDelegate {
   override fun onLocationChange(s:GeckoSession,url:String?,perms:List<GeckoSession.PermissionDelegate.ContentPermission>,gesture:Boolean) { if(url!=null && Urls.clean(url)!=null) current=url }
   override fun onCanGoBack(s:GeckoSession,value:Boolean) { canBack=value }
   override fun onCanGoForward(s:GeckoSession,value:Boolean) { canForward=value }
   override fun onLoadRequest(s:GeckoSession,request:GeckoSession.NavigationDelegate.LoadRequest):GeckoResult<AllowOrDeny> {
    val ok=Urls.navigationAllowed(request.uri)
    if(!ok) toast("此链接类型不受支持")
    return GeckoResult.fromValue(if(ok)AllowOrDeny.ALLOW else AllowOrDeny.DENY)
   }
   override fun onNewSession(s:GeckoSession,uri:String):GeckoResult<GeckoSession>? { Urls.clean(uri)?.let { session.loadUri(it) }; return null }
   override fun onLoadError(s:GeckoSession,uri:String?,error:WebRequestError):GeckoResult<String>? { runOnUiThread { error("页面加载失败（${error.code}）") }; return null }
  }
  session.contentDelegate=object:GeckoSession.ContentDelegate {
   override fun onTitleChange(s:GeckoSession,value:String?) { title=value ?: "" }
   override fun onFullScreen(s:GeckoSession,value:Boolean) { fullscreen=value }
   override fun onCrash(s:GeckoSession) { recover() }
   override fun onKill(s:GeckoSession) { recover() }
   override fun onExternalResponse(s:GeckoSession,response:WebResponse) { toast("首版暂不支持下载文件") }
  }
  session.progressDelegate=object:GeckoSession.ProgressDelegate {
   override fun onPageStart(s:GeckoSession,url:String) { loading.visibility=View.VISIBLE }
   override fun onProgressChange(s:GeckoSession,value:Int) { loading.progress=value }
   override fun onPageStop(s:GeckoSession,success:Boolean) { loading.visibility=View.GONE; if(success && current.isNotBlank()) save("recent",current,title,50) }
  }
  session.permissionDelegate=object:GeckoSession.PermissionDelegate {
   override fun onAndroidPermissionsRequest(s:GeckoSession,permissions:Array<out String>?,callback:GeckoSession.PermissionDelegate.Callback) { callback.reject(); toast("暂不支持此权限") }
  }
  val originalInput = session.textInput.delegate
  session.textInput.setDelegate(object:GeckoSession.TextInputDelegate by originalInput {
   override fun showSoftInput(s:GeckoSession) { editing=true; pointer.reset(); (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(gecko,InputMethodManager.SHOW_IMPLICIT) }
   override fun hideSoftInput(s:GeckoSession) { editing=false; (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(gecko.windowToken,0) }
  })
  session.promptDelegate=object:GeckoSession.PromptDelegate {
   override fun onAlertPrompt(s:GeckoSession,p:GeckoSession.PromptDelegate.AlertPrompt):GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
    val r=GeckoResult<GeckoSession.PromptDelegate.PromptResponse>(); AlertDialog.Builder(this@MainActivity).setMessage(p.message).setPositiveButton("确定") { _,_->r.complete(p.dismiss()) }.setOnCancelListener {r.complete(p.dismiss())}.show(); return r
   }
   override fun onButtonPrompt(s:GeckoSession,p:GeckoSession.PromptDelegate.ButtonPrompt):GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
    val r=GeckoResult<GeckoSession.PromptDelegate.PromptResponse>(); AlertDialog.Builder(this@MainActivity).setMessage(p.message).setPositiveButton("确定") { _,_->r.complete(p.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.POSITIVE)) }.setNegativeButton("取消") {_,_->r.complete(p.dismiss())}.setOnCancelListener {r.complete(p.dismiss())}.show(); return r
   }
   override fun onTextPrompt(s:GeckoSession,p:GeckoSession.PromptDelegate.TextPrompt):GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
    val r=GeckoResult<GeckoSession.PromptDelegate.PromptResponse>(); val input=EditText(this@MainActivity).apply { setText(p.defaultValue) }; AlertDialog.Builder(this@MainActivity).setMessage(p.message).setView(input).setPositiveButton("确定") { _,_->r.complete(p.confirm(input.text.toString())) }.setNegativeButton("取消") {_,_->r.complete(p.dismiss())}.setOnCancelListener {r.complete(p.dismiss())}.show(); return r
   }
   override fun onChoicePrompt(s:GeckoSession,p:GeckoSession.PromptDelegate.ChoicePrompt):GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
    val r=GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
    fun flatten(items:Array<GeckoSession.PromptDelegate.ChoicePrompt.Choice>):List<GeckoSession.PromptDelegate.ChoicePrompt.Choice> = items.flatMap { if(it.disabled || it.separator) emptyList() else it.items?.let(::flatten) ?: listOf(it) }
    val choices=flatten(p.choices); val labels=choices.map{it.label}.toTypedArray()
    val builder=AlertDialog.Builder(this@MainActivity).setTitle("选择").setOnCancelListener {r.complete(p.dismiss())}
    if(p.type==GeckoSession.PromptDelegate.ChoicePrompt.Type.MULTIPLE) {
     val selected=choices.filter{it.selected}.map{it.id}.toMutableSet()
     builder.setMultiChoiceItems(labels,choices.map{it.selected}.toBooleanArray()) {_,i,checked->if(checked)selected.add(choices[i].id) else selected.remove(choices[i].id)}.setPositiveButton("确定"){_,_->r.complete(p.confirm(selected.toTypedArray()))}.setNegativeButton("取消"){_,_->r.complete(p.dismiss())}
    } else builder.setItems(labels){_,i->r.complete(p.confirm(choices[i].id))}
    builder.show();return r
   }
  }
 }
 private fun recover() { loaded=false; error("网页进程已停止，重试可重新加载。") }
 private fun error(message:String) { if(isFinishing)return; AlertDialog.Builder(this).setMessage(message).setPositiveButton("重试") {_,_-> if(!session.isOpen)session.open(runtime!!); if(current.isNotBlank())open(current) }.setNegativeButton("首页") {_,_->showHome()}.show() }
 private fun list(key:String)=runCatching { JSONArray(prefs.getString(key,"[]")) }.getOrDefault(JSONArray())
 private fun save(key:String,url:String,name:String,limit:Int=200) {
  val out=JSONArray().put(JSONObject().put("url",url).put("title",name.ifBlank{url})); val old=list(key)
  for(i in 0 until old.length()) { val o=old.optJSONObject(i) ?: continue; if(o.optString("url")!=url && out.length()<limit) out.put(o) }
  prefs.edit().putString(key,out.toString()).apply()
 }
 private fun showHome() {
  if(!::session.isInitialized)return
  showingHome=true; session.setActive(false); pointer.reset(); browser.visibility=View.GONE; home.visibility=View.VISIBLE
  val body=column(); body.addView(text("RemoteWave · TV浏览器")); body.addView(button("输入网址") { address() }); body.addView(button("手机连接") { remoteDialog() })
  if(current.isNotBlank()) body.addView(button("继续浏览") { if(!loaded)open(current) else {showingHome=false;home.visibility=View.GONE;browser.visibility=View.VISIBLE;session.setActive(started);gecko.requestFocus()} })
  for(key in listOf("bookmarks","recent")) {
   body.addView(text(if(key=="bookmarks")"书签" else "最近访问")); val items=list(key)
   for(i in 0 until items.length()) { val o=items.optJSONObject(i) ?:continue; body.addView(button(o.optString("title")) { open(o.optString("url")) }.apply { setOnLongClickListener { AlertDialog.Builder(this@MainActivity).setMessage("删除这条记录？").setPositiveButton("删除") {_,_-> val out=JSONArray(); for(j in 0 until items.length())if(j!=i)out.put(items.get(j)); prefs.edit().putString(key,out.toString()).apply(); showHome() }.setNegativeButton("取消",null).show(); true } }) }
  }
  body.addView(button("设置与诊断") { settings() }); chain(body); home.removeAllViews(); home.addView(body); body.getChildAt(1).requestFocus()
 }
 private fun open(raw:String) {
  val url=Urls.clean(raw) ?: return toast("网址无效，请输入 HTTP 或 HTTPS 网址")
  if(!session.isOpen) { try {session.open(runtime!!)} catch(_:Exception){toast("网页内核恢复失败，请重启应用");return} }
  popup?.dismiss(); editing=false; loaded=true; current=url; showingHome=false; home.visibility=View.GONE; browser.visibility=View.VISIBLE; session.setActive(started); pointer.scrolling=false; session.loadUri(url); gecko.requestFocus()
 }
 private fun address() {
  val body=column(); val input=EditText(this).apply { id=View.generateViewId(); isSingleLine=true; hint="https://example.com"; setText(current); inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI }; body.addView(input)
  val paste=button("粘贴") { val clip=(getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).primaryClip; if(clip==null || clip.itemCount==0)toast("剪贴板中没有文字") else input.setText(clip.getItemAt(0).coerceToText(this)) };body.addView(paste)
  val d=AlertDialog.Builder(this).setTitle("输入网址").setView(body).setPositiveButton("打开",null).setNegativeButton("取消",null).create(); d.setOnShowListener { d.getButton(-1).setOnClickListener { val u=Urls.clean(input.text.toString()); if(u==null)input.error="网址无效" else {d.dismiss();open(u)} } }; popup=d; pointer.reset(); d.show()
  input.imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_GO
  input.setOnEditorActionListener {_,action,_->if(action==android.view.inputmethod.EditorInfo.IME_ACTION_GO){d.getButton(-1).performClick();true}else false}
  input.setOnFocusChangeListener {v,has->v.setBackgroundColor(if(has)0x665B4B10 else 0xFF263441.toInt())}
  input.setBackgroundColor(0x665B4B10)
  val focus=listOf<View>(input,paste,d.getButton(-1),d.getButton(-2))
  focus.forEachIndexed {i,v->v.nextFocusDownId=focus[(i+1)%focus.size].id;v.nextFocusUpId=focus[(i-1+focus.size)%focus.size].id;v.nextFocusForwardId=focus[(i+1)%focus.size].id}

 }
 private fun toolbar() {
  pointer.reset(); val body=column(); body.addView(text(current))
  fun action(label:String,fn:()->Unit) { body.addView(button(label) { popup?.dismiss();fn() }) }
  action("输入网址"){address()}; action(if(pointer.scrolling)"切换光标模式" else "切换滚动模式"){pointer.scrolling=!pointer.scrolling;toast(if(pointer.scrolling)"滚动模式：先把光标放在内容内，方向键模拟手指滑动，返回退出" else "光标模式")}
  if(canBack)action("后退"){session.goBack()}; if(canForward)action("前进"){session.goForward()}
  action("刷新"){session.reload()};action("停止加载"){session.stop()};action("添加书签"){save("bookmarks",current,title);toast("已保存书签")}
  action("手机连接"){remoteDialog()};action("首页"){showHome()};action("设置"){settings()};action("返回网页"){}
  chain(body); popup=AlertDialog.Builder(this).setTitle("工具栏 · 长按确认可打开").setView(ScrollView(this).apply{addView(body)}).create();popup!!.show();body.getChildAt(1).requestFocus()
 }
 private fun settings() {
  val body=column(); body.addView(text("${Build.MANUFACTURER} ${Build.MODEL}\nAndroid ${Build.VERSION.RELEASE} / API ${Build.VERSION.SDK_INT}\n${Build.SUPPORTED_ABIS.joinToString()}\nGeckoView 161.0.20261130185826\nRemoteWave 0.1.0"))
  body.addView(button(if(desktop)"切换到手机版网页" else "切换到桌面版网页") { desktop=!desktop; session.settings.userAgentMode=if(desktop)GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE;session.settings.viewportMode=if(desktop)GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE; if(!showingHome)session.reload();popup?.dismiss() })
  body.addView(button("清网页缓存（保留登录）") { runtime!!.storageController.clearData(StorageController.ClearFlags.ALL_CACHES).then {toast("缓存已清除");GeckoResult.fromValue<Void>(null)} })
  body.addView(button("清网站数据") { AlertDialog.Builder(this).setMessage("会删除所有网站登录和网页进度，书签保留。确定清除？").setPositiveButton("清除") {_,_->runtime!!.storageController.clearData(StorageController.ClearFlags.SITE_DATA);toast("已请求清除网站数据")}.setNegativeButton("取消",null).show() })
  body.addView(button("清最近访问") {prefs.edit().remove("recent").apply();toast("最近访问已清除")})
  body.addView(button("关闭手机连接") {remoteEnabled=false;stopRemote();popup?.dismiss()}); chain(body)
  popup=AlertDialog.Builder(this).setTitle("设置与诊断").setView(ScrollView(this).apply{addView(body)}).setNegativeButton("关闭",null).show()
 }
 private fun ip():String? {
  val n=connectivity.activeNetwork ?:return null; val caps=connectivity.getNetworkCapabilities(n) ?:return null
  if(!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))return null
  return connectivity.getLinkProperties(n)?.linkAddresses?.map{it.address}?.firstOrNull{it is java.net.Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress}?.hostAddress
 }
 private fun startRemote():Boolean {
  if(server!=null)return true
  val address=ip() ?:run {toast("未找到局域网地址，请连接家庭 Wi-Fi 或网线");return false}
  return try { lateinit var candidate:RemoteServer; candidate=RemoteServer(this,address) { url -> runOnUiThread { if(started && server===candidate)open(url) } };candidate.start(5000,false);server=candidate;true } catch(_:Exception){stopRemote();toast("手机连接启动失败，请重试");false}
 }
 private fun stopRemote() {server?.stop();server=null}
 private fun networkChanged() { if(remoteEnabled && server!=null && !server!!.authority.startsWith("${ip()}:")) {stopRemote();popup?.dismiss();toast("网络已改变，请重新打开手机连接扫码")} }
 private fun remoteDialog() {
  remoteEnabled=true;if(!startRemote())return
  val s=server!!;val url="http://${s.authority}/#${s.token}";val bits=QRCodeWriter().encode(url,BarcodeFormat.QR_CODE,360,360)
  val bitmap=Bitmap.createBitmap(360,360,Bitmap.Config.RGB_565);for(y in 0..359)for(x in 0..359)bitmap.setPixel(x,y,if(bits[x,y])Color.BLACK else Color.WHITE)
  val body=column();body.addView(ImageView(this).apply{setImageBitmap(bitmap);contentDescription="手机连接二维码"},LinearLayout.LayoutParams(dp(220),dp(220)))
  body.addView(text("手机扫码发送网址\n$url\n应用进入后台后连接失效；访客网络可能隔离设备。"))
  popup=AlertDialog.Builder(this).setTitle("手机连接").setView(ScrollView(this).apply{addView(body)}).setNegativeButton("关闭二维码",null).show()
 }
 override fun dispatchKeyEvent(event:KeyEvent):Boolean {
  if(!::pointer.isInitialized || showingHome || popup?.isShowing==true || editing)return super.dispatchKeyEvent(event)
  if(event.keyCode==KeyEvent.KEYCODE_MENU) {if(event.action==KeyEvent.ACTION_UP)toolbar();return true}
  return if(pointer.key(event))true else super.dispatchKeyEvent(event)
 }
 private fun back() {
  if(!::session.isInitialized) {finish();return}
  if(popup?.isShowing==true){popup?.dismiss();return}
  if(editing){editing=false;(getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(gecko.windowToken,0);return}
  if(pointer.scrolling){pointer.scrolling=false;toast("光标模式");return}
  if(fullscreen){session.exitFullScreen();return}
  if(!showingHome && canBack){session.goBack();return}
  if(!showingHome){showHome();return}
  AlertDialog.Builder(this).setMessage("退出 TV浏览器？").setPositiveButton("退出"){_,_->finish()}.setNegativeButton("取消",null).show()
 }
 // API 33+ uses the registered OnBackInvokedCallback; this fallback serves older TVs.
 @android.annotation.SuppressLint("GestureBackNavigation")
 @Deprecated("Deprecated in Java") override fun onBackPressed()=back()
 override fun onStart(){super.onStart();started=true;if(::session.isInitialized)session.setActive(!showingHome)}
 override fun onStop(){popup?.dismiss();started=false;if(::pointer.isInitialized)pointer.reset();if(::session.isInitialized)session.setActive(false);stopRemote();super.onStop()}
 override fun onWindowFocusChanged(hasFocus:Boolean){super.onWindowFocusChanged(hasFocus);if(!hasFocus && ::pointer.isInitialized)pointer.reset()}
 override fun onSaveInstanceState(out:Bundle){out.putString("url",current);super.onSaveInstanceState(out)}
 override fun onDestroy(){if(::connectivity.isInitialized)runCatching{connectivity.unregisterNetworkCallback(networkCallback)};stopRemote();if(::session.isInitialized)session.close();super.onDestroy()}
}
