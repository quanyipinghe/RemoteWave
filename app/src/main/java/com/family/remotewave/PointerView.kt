package com.family.remotewave
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.os.SystemClock
import org.mozilla.geckoview.GeckoSession

class PointerView(context: Context, private val session: GeckoSession, private val menu: () -> Unit) : View(context) {
 var scrolling = false
  set(value) { if(field!=value)reset(); field=value }
 private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
 private var px=100f; private var py=100f
 private val directions=mutableSetOf<Int>()
 private var started=0L; private var previous=0L
 private val confirm=ConfirmPress()
 private var running=false
 private val dragStep=ViewConfiguration.get(context).scaledTouchSlop*2f
 private var dragging=false
 private var dragDown=0L
 private var dragX=0f; private var dragY=0f
 private var mouseDown=0L
 init { isClickable=false; isFocusable=false; importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO }
 fun reset() { endDrag(true); directions.clear(); confirm.reset(); running=false; removeCallbacks(frame) }
 fun key(event: KeyEvent): Boolean {
  val code=event.keyCode
  if(code in listOf(KeyEvent.KEYCODE_DPAD_CENTER,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_NUMPAD_ENTER)) {
   if(event.action==KeyEvent.ACTION_DOWN) { confirm.down(SystemClock.uptimeMillis()); animateFrame() }
   else if(event.action==KeyEvent.ACTION_UP) {
    val held=confirm.longPress(SystemClock.uptimeMillis()); val tap=confirm.up(SystemClock.uptimeMillis())
    if(!event.isCanceled) { if(held) {reset();menu()} else if(tap)click() }
   }
   return true
  }
  if(code !in listOf(19,20,21,22)) return false
  if(event.action==KeyEvent.ACTION_DOWN) {
   if(directions.isEmpty()) started=SystemClock.uptimeMillis()
   if(scrolling && code !in directions)drag(if(code==21)dragStep else if(code==22)-dragStep else 0f,if(code==19)dragStep else if(code==20)-dragStep else 0f)
   directions.add(code); animateFrame()
  }
  else if(event.action==KeyEvent.ACTION_UP) { directions.remove(code); if(directions.isEmpty())endDrag(event.isCanceled) }
  return true
 }
 private fun animateFrame() { if(!running) { running=true; previous=SystemClock.uptimeMillis(); postOnAnimation(frame) } }
 private val frame=object:Runnable {
  override fun run() {
   if(!running)return
   val now=SystemClock.uptimeMillis(); val dt=(now-previous).coerceIn(1,50)/1000f; previous=now
   if(confirm.longPress(now)) { reset(); menu(); return }
   val dx=(if(22 in directions)1 else 0)-(if(21 in directions)1 else 0)
   val dy=(if(20 in directions)1 else 0)-(if(19 in directions)1 else 0)
   if(scrolling) { if(dx!=0 || dy!=0) { val speed=420f*resources.displayMetrics.density; drag(-dx*dt*speed,-dy*dt*speed) } }
   else {
    val speed=resources.displayMetrics.density*(if(now-started>700)420 else 180)
    px=(px+dx*dt*speed).coerceIn(0f,(width-1).coerceAtLeast(0).toFloat()); py=(py+dy*dt*speed).coerceIn(0f,(height-1).coerceAtLeast(0).toFloat())
    if(dx!=0 || dy!=0) mouse(MotionEvent.ACTION_HOVER_MOVE,0)
   }
   invalidate(); if(directions.isEmpty() && !confirm.active) { running=false; return }; postOnAnimation(this)
  }
 }
 private fun mouse(action:Int, buttons:Int) {
  val now=SystemClock.uptimeMillis()
  val props=arrayOf(MotionEvent.PointerProperties().apply { id=0; toolType=MotionEvent.TOOL_TYPE_MOUSE })
  val coords=arrayOf(MotionEvent.PointerCoords().apply { x=px; y=py; pressure=if(buttons==0)0f else 1f; size=1f })
  if(action==MotionEvent.ACTION_DOWN) mouseDown=now
  val e=MotionEvent.obtain(mouseDown,now,action,1,props,coords,0,buttons,1f,1f,0,0,android.view.InputDevice.SOURCE_MOUSE,0)
  if(action==MotionEvent.ACTION_HOVER_MOVE)session.panZoomController.onMotionEvent(e) else session.panZoomController.onTouchEvent(e); e.recycle()
 }
 private fun drag(dx:Float,dy:Float) {
  if(width<=dragStep*2 || height<=dragStep*2)return
  val fresh=!dragging
  if(fresh) {
   dragging=true; dragDown=SystemClock.uptimeMillis()
   dragX=px.coerceIn(dragStep,width-dragStep); dragY=py.coerceIn(dragStep,height-dragStep)
   dragEvent(MotionEvent.ACTION_DOWN)
  }
  // A fresh swipe must cross touch slop even for a brief remote key press.
  val scale=if(fresh)maxOf(1f,dragStep/maxOf(kotlin.math.abs(dx),kotlin.math.abs(dy))) else 1f
  dragX=(dragX+dx*scale).coerceIn(1f,width-1f); dragY=(dragY+dy*scale).coerceIn(1f,height-1f)
  dragEvent(MotionEvent.ACTION_MOVE)
  if(dragX<=1f || dragX>=width-1f || dragY<=1f || dragY>=height-1f)endDrag(false)
 }
 private fun dragEvent(action:Int) {
  val event=MotionEvent.obtain(dragDown,SystemClock.uptimeMillis(),action,dragX,dragY,0)
  event.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
  session.panZoomController.onTouchEvent(event); event.recycle()
 }
 private fun endDrag(cancel:Boolean) {
  if(!dragging)return
  dragging=false; dragEvent(if(cancel)MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP)
 }
 private fun click() { mouse(MotionEvent.ACTION_DOWN,MotionEvent.BUTTON_PRIMARY); mouse(MotionEvent.ACTION_UP,0) }
 override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int) { reset(); px=px.coerceIn(0f,(w-1).coerceAtLeast(0).toFloat());py=py.coerceIn(0f,(h-1).coerceAtLeast(0).toFloat()) }
 override fun onDraw(canvas: Canvas) {
  paint.color=android.graphics.Color.BLACK; paint.style=Paint.Style.STROKE; paint.strokeWidth=4f*resources.displayMetrics.density
  canvas.drawCircle(px,py,10f*resources.displayMetrics.density,paint); paint.color=if(scrolling)0xFFFFC93C.toInt() else android.graphics.Color.WHITE; paint.strokeWidth=2f*resources.displayMetrics.density; canvas.drawCircle(px,py,10f*resources.displayMetrics.density,paint)
 }
}
