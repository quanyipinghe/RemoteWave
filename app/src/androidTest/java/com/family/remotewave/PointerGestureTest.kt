package com.family.remotewave

import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import fi.iki.elonen.NanoHTTPD
import java.util.concurrent.ConcurrentHashMap

class PointerGestureTest {
 @Test fun canvasDragCancelAndClick() {
  val instrumentation=InstrumentationRegistry.getInstrumentation()
  val events=ConcurrentHashMap.newKeySet<String>()
  val html=instrumentation.targetContext.assets.open("touch-scroll.html").bufferedReader().use { it.readText() }
  val server=object:NanoHTTPD("127.0.0.1",0) {
   override fun serve(session:IHTTPSession):Response {
    if(session.uri=="/")return newFixedLengthResponse(Response.Status.OK,"text/html; charset=utf-8",html)
    if(session.uri in listOf("/ready","/dragged","/cancelled","/clicked"))events.add(session.uri.drop(1))
    return newFixedLengthResponse("ok").apply { addHeader("Cache-Control","no-store") }
   }
  }
  server.start(5000,false)
  val activity=instrumentation.startActivitySync(Intent(instrumentation.targetContext,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
  val launch="am start --activity-reorder-to-front -n ${activity.componentName.flattenToString()}"
  android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(launch)).use { it.readBytes() }
  fun ui(action:()->Unit)=instrumentation.runOnMainSync(action)
  fun awaitEvent(value:String) {
   val deadline=SystemClock.uptimeMillis()+15000
   while(SystemClock.uptimeMillis()<deadline) {
    if(value in events)return
    SystemClock.sleep(100)
   }
   fail("Page did not send event: $value")
  }
  try {
   val focusDeadline=SystemClock.uptimeMillis()+15000
   var focused=false
   while(!focused && SystemClock.uptimeMillis()<focusDeadline) { ui { focused=activity.hasWindowFocus() };if(!focused)SystemClock.sleep(50) }
   assertTrue("Activity must have input focus before native gestures",focused)
   ui { MainActivity::class.java.getDeclaredMethod("open",String::class.java).apply { isAccessible=true }.invoke(activity,"http://127.0.0.1:${server.listeningPort}/") }
   awaitEvent("ready")
   lateinit var pointer:PointerView
   ui {
    pointer=MainActivity::class.java.getDeclaredField("pointer").apply { isAccessible=true }.get(activity) as PointerView
    PointerView::class.java.getDeclaredField("py").apply { isAccessible=true }.setFloat(pointer,pointer.height/2f)
    pointer.scrolling=true
    activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_DOWN))
   }
   SystemClock.sleep(350)
   ui { activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_DOWN)) }
   awaitEvent("dragged")
   ui { activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_DOWN)) }
   SystemClock.sleep(50)
   ui { pointer.reset() }
   awaitEvent("cancelled")
   ui {
    activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_CENTER))
    activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_CENTER))
   }
   awaitEvent("clicked")
  } finally { ui { activity.finish() };server.stop() }
 }
}
