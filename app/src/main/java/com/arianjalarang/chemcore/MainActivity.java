package com.arianjalarang.chemcore;
import android.app.*;import android.content.*;import android.net.*;import android.os.Bundle;import android.webkit.*;
import org.json.*;import java.io.*;import android.os.Build;import android.graphics.Rect;import com.google.mlkit.vision.common.InputImage;import com.google.mlkit.vision.text.*;import com.google.mlkit.vision.text.latin.TextRecognizerOptions;import android.os.Handler;import android.os.Looper;import android.content.pm.PackageInstaller;import java.net.*;import java.util.Scanner;
public class MainActivity extends Activity {
 private WebView web; private ConnectivityManager cm; private ConnectivityManager.NetworkCallback cb; private boolean showing;
 @Override protected void onCreate(Bundle b){
  super.onCreate(b); web=new WebView(this); setContentView(web);
  web.getSettings().setJavaScriptEnabled(true); web.getSettings().setDomStorageEnabled(true);
  web.addJavascriptInterface(new Bridge(),"Android");
  web.setWebChromeClient(new WebChromeClient());
  web.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
    String s=r.getUrl().getScheme();
    if("https".equals(s)||"http".equals(s)){open(r.getUrl().toString());return true;}
    return false;
   }});
  web.loadUrl("file:///android_asset/index.html");
  cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
  cb=new ConnectivityManager.NetworkCallback(){@Override public void onAvailable(Network n){check(false);}};
  cm.registerDefaultNetworkCallback(cb);
 }
 class Bridge {
  @JavascriptInterface public int version(){return BuildConfig.VERSION_CODE;}
  @JavascriptInterface public String notes(){try(Scanner s=new Scanner(getAssets().open("notes.txt"),"UTF-8")){return s.useDelimiter("\\A").next();}catch(Exception e){return "";}}
  @JavascriptInterface public void recognize(String a,String b){runOnUiThread(()->read(new String[]{a,b},0,new JSONArray()));}
  @JavascriptInterface public void scan(){runOnUiThread(()->pick());}
  @JavascriptInterface public void checkUpdate(){check(true);}
  @JavascriptInterface public void startUpdate(){runOnUiThread(()->download());}
  @JavascriptInterface public void share(String kind,String text){runOnUiThread(()->{
   Intent i=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text);
   try{
    if("sms".equals(kind))startActivity(new Intent(Intent.ACTION_SENDTO,Uri.parse("smsto:")).putExtra("sms_body",text));
    else if("tg".equals(kind))startActivity(i.setPackage("org.telegram.messenger"));
    else startActivity(Intent.createChooser(i,"ChemCore"));
   }catch(Exception e){startActivity(Intent.createChooser(i.setPackage(null),"ChemCore"));}
  });}
  @JavascriptInterface public boolean isDark(){return (getResources().getConfiguration().uiMode&48)==32;}
  @JavascriptInterface public void setBars(String color,boolean light){runOnUiThread(()->{try{
   int c=android.graphics.Color.parseColor(color);
   getWindow().setStatusBarColor(c);
   getWindow().getDecorView().setSystemUiVisibility(light?android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR:0);
  }catch(Exception ignored){}});}
 }
 @Override public void onConfigurationChanged(android.content.res.Configuration c){super.onConfigurationChanged(c);web.evaluateJavascript("window.chemTheme&&chemTheme()",null);}
 private void open(String u){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(u)));}catch(Exception ignored){}}
 private volatile String seen="";
 private final Handler timer=new Handler(Looper.getMainLooper());
 private final Runnable poll=new Runnable(){@Override public void run(){new Thread(()->peek()).start();timer.postDelayed(this,60000);}};
 @Override protected void onResume(){super.onResume();timer.removeCallbacks(poll);timer.postDelayed(poll,5000);}
 @Override protected void onPause(){timer.removeCallbacks(poll);super.onPause();}
 // Redirect of releases/latest is read instead of the API, which allows only 60 requests an hour.
 private void peek(){try{
  HttpURLConnection c=(HttpURLConnection)new URL("https://github.com/MEHRDAD1370/Chemical/releases/latest").openConnection();
  c.setInstanceFollowRedirects(false);c.setRequestMethod("HEAD");c.setConnectTimeout(10000);c.setReadTimeout(10000);
  String loc=c.getHeaderField("Location");c.disconnect();if(loc==null)return;
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("/tag/[^/]*?(\\d+)$").matcher(loc);
  if(m.find()&&Integer.parseInt(m.group(1))>BuildConfig.VERSION_CODE&&!loc.endsWith("/"+seen))check(false);
 }catch(Exception ignored){}}
 private volatile String apk; private volatile boolean busy;
 private void js(String code){runOnUiThread(()->web.evaluateJavascript(code,null));}
 private void check(boolean manual){new Thread(()->{try{
  if(!manual)Thread.sleep(3000);
  HttpURLConnection c=(HttpURLConnection)new URL("https://api.github.com/repos/MEHRDAD1370/Chemical/releases/latest").openConnection();
  c.setConnectTimeout(10000);c.setReadTimeout(10000);
  JSONObject j;try(Scanner s=new Scanner(c.getInputStream(),"UTF-8")){j=new JSONObject(s.useDelimiter("\\A").next());}
  String tag=j.getString("tag_name");
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("(\\d+)\\D*$").matcher(tag);
  if(!m.find()||Integer.parseInt(m.group(1))<=BuildConfig.VERSION_CODE){if(manual)js("ccStatus('برنامه به‌روز است')");return;}
  JSONArray a=j.getJSONArray("assets");
  for(int i=0;i<a.length();i++){String u=a.getJSONObject(i).getString("browser_download_url");if(u.endsWith(".apk"))apk=u;}
  if(apk==null&&manual)js("ccStatus('فایل APK در Release نیست')");
  if(apk!=null&&!busy){
   String call="ccUpdate("+JSONObject.quote(tag)+","+JSONObject.quote(j.optString("body",""))+")";
   runOnUiThread(()->{
    if(manual)web.evaluateJavascript("document.getElementById('ccSheet').close();"+call,null);
    else if(!tag.equals(seen))web.evaluateJavascript("window.ccUpdate&&!document.querySelector('dialog[open]')?(window."+call+",1):0",v->{if("1".equals(v))seen=tag;});
   });
  }
 }catch(Exception e){if(manual)js("ccStatus('بررسی ناموفق بود؛ اینترنت را بررسی کنید')");}}).start();}
 private void download(){
  if(Build.VERSION.SDK_INT>=26&&!getPackageManager().canRequestPackageInstalls()){
   js("ccProgress(0,'اجازه نصب را فعال کنید، سپس برنامه را دوباره باز کنید.')");
   startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));return;}
  if(busy||apk==null)return; busy=true;
  new Thread(()->{try{
   HttpURLConnection c=(HttpURLConnection)new URL(apk).openConnection();
   long total=c.getContentLength(),done=0;int last=-1,n;byte[] buf=new byte[65536];
   PackageInstaller pi=getPackageManager().getPackageInstaller();
   int id=pi.createSession(new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL));
   try(PackageInstaller.Session s=pi.openSession(id)){
    try(InputStream in=c.getInputStream();OutputStream out=s.openWrite("app",0,-1)){
     while((n=in.read(buf))>0){out.write(buf,0,n);done+=n;int p=total>0?(int)(done*100/total):0;if(p!=last){last=p;js("ccProgress("+p+",'در حال دانلود')");}}
     if(total>0&&done!=total)throw new IOException();
     s.fsync(out);
    }
    js("ccProgress(100,'در حال نصب')");
    Intent i=new Intent(this,MainActivity.class).setAction("INSTALL");
    s.commit(PendingIntent.getActivity(this,0,i,PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0)).getIntentSender());
   }
  }catch(Exception e){js("ccProgress(0,'دانلود ناموفق بود. اینترنت را بررسی کنید و برنامه را دوباره باز کنید.')");}
  busy=false;}).start();}
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i);
  if(!"INSTALL".equals(i.getAction()))return;
  int st=i.getIntExtra(PackageInstaller.EXTRA_STATUS,-1);
  if(st==PackageInstaller.STATUS_PENDING_USER_ACTION)startActivity((Intent)i.getParcelableExtra(Intent.EXTRA_INTENT));
  else if(st!=PackageInstaller.STATUS_SUCCESS)js("ccProgress(0,'نصب انجام نشد.')");
 }
 @Override public void onBackPressed(){web.evaluateJavascript("window.ccBack?ccBack():false",v->{if(!"true".equals(v))finish();});}
 private Uri shot;
 private void pick(){
  Intent gallery=new Intent(Intent.ACTION_GET_CONTENT).setType("image/*");
  Intent chooser=Intent.createChooser(gallery,"عکس برگه شیفت");
  shot=null;
  if(Build.VERSION.SDK_INT>=29){
   shot=getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,new ContentValues());
   chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS,new Intent[]{new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).putExtra(android.provider.MediaStore.EXTRA_OUTPUT,shot)});
  }
  startActivityForResult(chooser,7);
 }
 @Override protected void onActivityResult(int req,int res,Intent d){
  super.onActivityResult(req,res,d);
  if(req!=7||res!=RESULT_OK)return;
  Uri u=d!=null&&d.getData()!=null?d.getData():shot;
  new Thread(()->{try(InputStream in=getContentResolver().openInputStream(u)){
   ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[65536];int n;
   while((n=in.read(buf))>0)out.write(buf,0,n);
   js("ccCrop('data:image/jpeg;base64,"+android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP)+"')");
  }catch(Throwable e){js("ccScan([])");}}).start();
 }
 private void read(String[] images,int i,JSONArray all){
  if(i==images.length){js("ccScan("+all+")");return;}
  try{
   byte[] b=android.util.Base64.decode(images[i],android.util.Base64.DEFAULT);
   TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(InputImage.fromBitmap(android.graphics.BitmapFactory.decodeByteArray(b,0,b.length),0))
   .addOnSuccessListener(t->{JSONArray page=new JSONArray();
    for(Text.TextBlock k:t.getTextBlocks())for(Text.Line l:k.getLines())for(Text.Element e:l.getElements()){
     Rect r=e.getBoundingBox();if(r!=null)page.put(new JSONArray().put(e.getText()).put(r.centerX()).put(r.centerY()).put(r.height()));}
    all.put(page);read(images,i+1,all);})
   .addOnFailureListener(e->read(images,i+1,all));
  }catch(Exception e){read(images,i+1,all);}
 }
 @Override protected void onDestroy(){cm.unregisterNetworkCallback(cb);web.destroy();super.onDestroy();}
}
