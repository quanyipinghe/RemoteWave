package com.family.remotewave
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.view.KeyEvent
import android.view.MotionEvent
import android.os.SystemClock
import org.mozilla.geckoview.GeckoSession

class PointerView(context: Context, private val session: GeckoSession, private val menu: () -> Unit) : View(context) {
 var scrolling = false
 private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
 private var px=100f; private var py=100f
 private val directions=mutableSetOf<Int>()
 private var started=0L; private var previous=0L
 private val confirm=ConfirmPress()
 private var running=false
 private var mouseDown=0L
 init { isClickable=false; isFocusable=false; importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO }
 fun reset() { directions.clear(); confirm.reset(); running=false; removeCallbacks(frame) }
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
  if(event.action==KeyEvent.ACTION_DOWN) { if(directions.isEmpty()) started=SystemClock.uptimeMillis(); directions.add(code); animateFrame() }
  else if(event.action==KeyEvent.ACTION_UP) directions.remove(code)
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
   if(scrolling) { if(dx!=0 || dy!=0) wheel(-dx*dt*12,-dy*dt*12) }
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
 private fun wheel(x:Float,y:Float) {
  val now=SystemClock.uptimeMillis()
  val p=arrayOf(MotionEvent.PointerProperties().apply { id=0; toolType=MotionEvent.TOOL_TYPE_MOUSE })
  val c=arrayOf(MotionEvent.PointerCoords().apply { this.x=px; this.y=py; setAxisValue(MotionEvent.AXIS_HSCROLL,x); setAxisValue(MotionEvent.AXIS_VSCROLL,y) })
  val e=MotionEvent.obtain(now,now,MotionEvent.ACTION_SCROLL,1,p,c,0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_MOUSE,0)
  session.panZoomController.onMotionEvent(e); e.recycle()
 }
 private fun click() { mouse(MotionEvent.ACTION_DOWN,MotionEvent.BUTTON_PRIMARY); mouse(MotionEvent.ACTION_UP,0) }
 override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int) { px=px.coerceIn(0f,(w-1).coerceAtLeast(0).toFloat());py=py.coerceIn(0f,(h-1).coerceAtLeast(0).toFloat()) }
 override fun onDraw(canvas: Canvas) {
  paint.color=android.graphics.Color.BLACK; paint.style=Paint.Style.STROKE; paint.strokeWidth=4f*resources.displayMetrics.density
  canvas.drawCircle(px,py,10f*resources.displayMetrics.density,paint); paint.color=if(scrolling)0xFFFFC93C.toInt() else android.graphics.Color.WHITE; paint.strokeWidth=2f*resources.displayMetrics.density; canvas.drawCircle(px,py,10f*resources.displayMetrics.density,paint)
 }
}
