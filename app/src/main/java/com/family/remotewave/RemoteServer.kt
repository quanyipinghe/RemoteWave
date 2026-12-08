package com.family.remotewave

import android.content.Context
import fi.iki.elonen.NanoHTTPD
import org.json.JSONObject
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.ArrayBlockingQueue

class RemoteServer(private val context: Context, ip: String, private val navigate: (String) -> Unit) : NanoHTTPD(ip, 0) {
 val token = ByteArray(32).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
 private val pool = ThreadPoolExecutor(4,4,0,TimeUnit.MILLISECONDS,ArrayBlockingQueue<Runnable>(4))
 @Volatile private var enabled = true
 private var lastRequest = 0L
 val authority: String get() = "$hostname:$listeningPort"
 init {
  setAsyncRunner(object : AsyncRunner {
   private val clients = java.util.Collections.synchronizedSet(mutableSetOf<ClientHandler>())
   override fun exec(handler: ClientHandler) { clients.add(handler); try { pool.execute(handler) } catch (_: java.util.concurrent.RejectedExecutionException) { handler.close(); clients.remove(handler) } }
   override fun closed(handler: ClientHandler) { clients.remove(handler) }
   override fun closeAll() { synchronized(clients) { clients.toList().forEach { it.close() }; clients.clear() } }
  })
 }
 override fun stop() { enabled = false; super.stop(); pool.shutdownNow() }
 override fun serve(session: IHTTPSession): Response {
  fun response(code: Response.IStatus, body: String, mime: String = "text/plain; charset=utf-8") = newFixedLengthResponse(code,mime,body).apply {
   addHeader("Cache-Control","no-store"); addHeader("Referrer-Policy","no-referrer"); addHeader("X-Content-Type-Options","nosniff")
   addHeader("Content-Security-Policy","default-src 'self'; frame-ancestors 'none'; base-uri 'none'")
  }
  if (!enabled) return response(Response.Status.SERVICE_UNAVAILABLE,"连接已关闭")
  if (session.headers["host"] != authority) return response(Response.Status.FORBIDDEN,"Host")
  if (session.method == Method.GET) {
   val asset = when(session.uri) { "/" -> "remote.html"; "/remote.js" -> "remote.js"; "/remote.css" -> "remote.css"; else -> return response(Response.Status.NOT_FOUND,"Not found") }
   val mime = when(asset) { "remote.js" -> "application/javascript"; "remote.css" -> "text/css"; else -> "text/html; charset=utf-8" }
   return response(Response.Status.OK,context.assets.open(asset).bufferedReader().use { it.readText() },mime)
  }
  if(session.uri != "/api/navigate" || session.method != Method.POST) return response(Response.Status.NOT_FOUND,"Not found")
  val size = session.headers["content-length"]?.toIntOrNull() ?: -1
  val status = remoteStatus(token,session.headers["authorization"],authority,session.headers["host"],session.headers["origin"],size)
  if(status != 200) return response(Response.Status.lookup(status),"请求被拒绝")
  if(session.headers["content-type"]?.substringBefore(';') != "application/json" || session.headers.containsKey("transfer-encoding")) return response(Response.Status.BAD_REQUEST,"JSON required")
  synchronized(this) { val now = System.nanoTime(); if(now-lastRequest < 200_000_000) return response(Response.Status.TOO_MANY_REQUESTS,"稍后重试"); lastRequest=now }
  return try {
   val bytes = ByteArray(size); var offset=0
   while(offset < size) { val n=session.inputStream.read(bytes,offset,size-offset); if(n<0) throw java.io.EOFException(); offset+=n }
   val url=Urls.clean(JSONObject(String(bytes,Charsets.UTF_8)).getString("url")) ?: return response(Response.Status.BAD_REQUEST,"网址无效")
   if(!enabled) return response(Response.Status.SERVICE_UNAVAILABLE,"连接已关闭")
   navigate(url); response(Response.Status.ACCEPTED,"已接收")
  } catch (_: Exception) { response(Response.Status.BAD_REQUEST,"网址无效") }
 }
}
