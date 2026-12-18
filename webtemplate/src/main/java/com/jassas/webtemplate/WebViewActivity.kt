package com.jassas.webtemplate
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
class WebViewActivity : Activity() {
    private lateinit var web: WebView
    private val mimes=mapOf("html" to "text/html","htm" to "text/html","css" to "text/css","js" to "application/javascript","json" to "application/json","png" to "image/png","jpg" to "image/jpeg","jpeg" to "image/jpeg","gif" to "image/gif","svg" to "image/svg+xml","webp" to "image/webp","ico" to "image/x-icon","woff" to "font/woff","woff2" to "font/woff2","ttf" to "font/ttf","otf" to "font/otf","txt" to "text/plain","mp3" to "audio/mpeg","mp4" to "video/mp4","wasm" to "application/wasm")
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web=WebView(this);setContentView(web)
        val cfg=runCatching{JSONObject(assets.open("jassas-config.json").bufferedReader().use{it.readText()})}.getOrNull()
        title=cfg?.optString("name")?.ifBlank{null}?:"Jassas App"
        val start=cfg?.optString("start")?.ifBlank{null}?:"index.html"
        web.settings.javaScriptEnabled=true;web.settings.domStorageEnabled=true
        web.settings.allowFileAccess=false;web.settings.allowContentAccess=false
        web.webViewClient=object:WebViewClient(){
            override fun shouldInterceptRequest(v:WebView,r:WebResourceRequest):WebResourceResponse?{
                val u=r.url
                if(u.scheme!="https"||u.host!="appassets.androidplatform.net")return null
                var path=u.path?:return null
                if(!path.startsWith("/assets/"))return null
                path=path.removePrefix("/assets/")
                if(path.isEmpty()||path.endsWith("/"))path+="index.html"
                return runCatching{val ext=path.substringAfterLast('.',"").lowercase()
                    WebResourceResponse(mimes[ext]?:"application/octet-stream","utf-8",assets.open(path))}.getOrNull()
            }
            override fun shouldOverrideUrlLoading(v:WebView,r:WebResourceRequest):Boolean{
                val u=r.url
                if(u.host=="appassets.androidplatform.net")return false
                return runCatching{startActivity(Intent(Intent.ACTION_VIEW,u));true}.getOrDefault(false)
            }
        }
        web.loadUrl("https://appassets.androidplatform.net/assets/www/$start")
    }
    @Deprecated("Deprecated in Java")
    override fun onBackPressed(){if(web.canGoBack())web.goBack()else super.onBackPressed()}
}
