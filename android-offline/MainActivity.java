package pl.danos.kalendarz.offline;
import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.net.Uri;
import android.webkit.*;
import android.widget.Toast;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public class MainActivity extends Activity {
 static final String HOST="appassets.androidplatform.net";
 static final String START="https://"+HOST+"/assets/index.html";
 static final String REMOTE="https://danydevito111990-sys.github.io/kalendarz-zmian-pro-czysty/index.html";
 WebView web;
 ValueCallback<Uri[]> picker;
 byte[] pending;
 boolean updating;
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  web=new WebView(this);setContentView(web);
  WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setSupportMultipleWindows(false);
  web.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !START.equals(r.getUrl().toString());}
   @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
    Uri u=r.getUrl();if(!"https".equals(u.getScheme())||!HOST.equals(u.getHost()))return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
    String p=u.getPath();if(p==null||!p.startsWith("/assets/"))return null;String name=p.substring(8);if(!name.matches("index\\.html|icon-192\\.png|icon-512\\.png|manifest\\.webmanifest|sw\\.js"))return null;
    try{InputStream in=name.equals("index.html")?new ByteArrayInputStream(patchedHtml(readIndex())):getAssets().open(name);String mime=name.endsWith(".html")?"text/html":name.endsWith(".png")?"image/png":name.endsWith(".js")?"application/javascript":"application/manifest+json";return new WebResourceResponse(mime,name.endsWith(".png")?null:"UTF-8",in);}catch(Exception e){return null;}
   }
  });
  web.setWebChromeClient(new WebChromeClient(){
   @Override public boolean onShowFileChooser(WebView w,ValueCallback<Uri[]> cb,FileChooserParams p){if(picker!=null)picker.onReceiveValue(null);picker=cb;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");try{startActivityForResult(i,101);}catch(Exception e){picker.onReceiveValue(null);picker=null;}return true;}
  });
  web.addJavascriptInterface(new Bridge(),"KzpAndroid");web.loadUrl(START);
 }
 byte[] readAll(InputStream in)throws IOException{try(InputStream src=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=src.read(b))!=-1){if(out.size()+n>5000000)throw new IOException("Za duży plik");out.write(b,0,n);}return out.toByteArray();}}
 byte[] readIndex()throws IOException{File local=new File(getFilesDir(),"index-update.html");return readAll(local.exists()?new FileInputStream(local):getAssets().open("index.html"));}
 byte[] patchedHtml(byte[] data){String h=new String(data,StandardCharsets.UTF_8);String hook="<script>(function(){const old=HTMLAnchorElement.prototype.click;HTMLAnchorElement.prototype.click=function(){if(this.download&&this.href.startsWith('blob:')){const name=this.download;fetch(this.href).then(r=>r.blob()).then(blob=>{const f=new FileReader();f.onload=()=>KzpAndroid.saveFile(name,blob.type,String(f.result).split(',')[1]);f.readAsDataURL(blob)}).catch(()=>alert('Nie można zapisać pliku'));return}return old.call(this)};window.addEventListener('DOMContentLoaded',()=>{const b=document.getElementById('checkUpdate');if(b)b.onclick=()=>KzpAndroid.checkUpdate()});})();</script>";h=h.replace("if(\"serviceWorker\" in navigator &&","if(false &&");int pos=h.lastIndexOf("</body>");return (pos<0?h+hook:h.substring(0,pos)+hook+h.substring(pos)).getBytes(StandardCharsets.UTF_8);}
 public static class BackupProvider extends android.content.ContentProvider{
  @Override public boolean onCreate(){return true;}
  private File resolve(Uri uri)throws FileNotFoundException{java.util.List<String> parts=uri.getPathSegments();if(parts.size()!=2||!parts.get(0).matches("[a-f0-9]{32}")||!parts.get(1).matches("kalendarz-zmian-pro-kopia-\\d{4}-\\d{2}-\\d{2}\\.json"))throw new FileNotFoundException();File f=new File(new File(new File(getContext().getCacheDir(),"email-backups"),parts.get(0)),parts.get(1));if(!f.isFile())throw new FileNotFoundException();return f;}
  @Override public String getType(Uri uri){return "application/json";}
  @Override public android.os.ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{if(!"r".equals(mode))throw new FileNotFoundException();return android.os.ParcelFileDescriptor.open(resolve(uri),android.os.ParcelFileDescriptor.MODE_READ_ONLY);}
  @Override public android.database.Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){try{File f=resolve(uri);String[] columns=projection==null?new String[]{"_display_name","_size"}:projection;android.database.MatrixCursor c=new android.database.MatrixCursor(columns);Object[] values=new Object[columns.length];for(int n=0;n<columns.length;n++)values[n]="_display_name".equals(columns[n])?f.getName():"_size".equals(columns[n])?Long.valueOf(f.length()):null;c.addRow(values);return c;}catch(FileNotFoundException e){return null;}}
  @Override public Uri insert(Uri uri,android.content.ContentValues v){throw new UnsupportedOperationException();}
  @Override public int delete(Uri uri,String s,String[] args){throw new UnsupportedOperationException();}
  @Override public int update(Uri uri,android.content.ContentValues v,String s,String[] args){throw new UnsupportedOperationException();}
 }
 class Bridge{
  @JavascriptInterface public void emailBackup(String address,String name,String b64){runOnUiThread(()->{try{if(address==null||address.length()>254||!android.util.Patterns.EMAIL_ADDRESS.matcher(address).matches()||name==null||!name.matches("kalendarz-zmian-pro-kopia-\\d{4}-\\d{2}-\\d{2}\\.json")||b64==null||b64.length()>6700000)throw new IOException("Nieprawidłowe dane kopii");byte[] bytes=Base64.decode(b64,Base64.DEFAULT);if(bytes.length>5000000)throw new IOException("Kopia przekracza 5 MB");File root=new File(getCacheDir(),"email-backups");File[] old=root.listFiles();if(old!=null)for(File d:old)if(d.isDirectory()&&System.currentTimeMillis()-d.lastModified()>7L*86400000L){File[] ff=d.listFiles();if(ff!=null)for(File f:ff)f.delete();d.delete();}String token=java.util.UUID.randomUUID().toString().replace("-","");File dir=new File(root,token);if(!dir.mkdirs())throw new IOException("Nie można przygotować załącznika");File target=new File(dir,name);try(FileOutputStream out=new FileOutputStream(target)){out.write(bytes);}Uri uri=new Uri.Builder().scheme("content").authority(getPackageName()+".backup").appendPath(token).appendPath(name).build();Intent i=new Intent(Intent.ACTION_SEND);i.setType("application/json");i.putExtra(Intent.EXTRA_EMAIL,new String[]{address});i.putExtra(Intent.EXTRA_SUBJECT,"Kopia bezpieczeństwa Kalendarz Zmian PRO");i.putExtra(Intent.EXTRA_TEXT,"W załączniku kopia bezpieczeństwa Kalendarza Zmian PRO.");i.putExtra(Intent.EXTRA_STREAM,uri);i.setClipData(android.content.ClipData.newRawUri(name,uri));i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);Intent chooser=Intent.createChooser(i,"Wybierz aplikację pocztową");chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(chooser);}catch(Exception e){Toast.makeText(MainActivity.this,"Nie udało się przygotować poczty: "+e.getMessage(),Toast.LENGTH_LONG).show();}});}

  @JavascriptInterface public void saveFile(String name,String mime,String b64){runOnUiThread(()->{try{if(pending!=null){Toast.makeText(MainActivity.this,"Najpierw zakończ zapis poprzedniego pliku",Toast.LENGTH_SHORT).show();return;}pending=Base64.decode(b64,Base64.DEFAULT);Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(name.endsWith(".pdf")?"application/pdf":"application/json");i.putExtra(Intent.EXTRA_TITLE,name.replaceAll("[/\\\\]","_"));startActivityForResult(i,102);}catch(Exception e){pending=null;Toast.makeText(MainActivity.this,"Błąd zapisu",Toast.LENGTH_LONG).show();}});}
  @JavascriptInterface public void checkUpdate(){runOnUiThread(()->{if(updating)return;updating=true;Toast.makeText(MainActivity.this,"Sprawdzanie aktualizacji",Toast.LENGTH_SHORT).show();new Thread(()->{String message;boolean changed=false;try{HttpsURLConnectionSafe c=new HttpsURLConnectionSafe(REMOTE);byte[] bytes=c.read();String h=new String(bytes,StandardCharsets.UTF_8);if(!h.contains("Kalendarz Zmian PRO")||!h.contains("kzp_25_clean_install")||!h.contains("</html>"))throw new IOException("Nieprawidłowy plik aktualizacji");if(java.util.Arrays.equals(bytes,readIndex()))message="Masz aktualną wersję.";else{File temp=new File(getFilesDir(),"index-update.tmp"),target=new File(getFilesDir(),"index-update.html");try(FileOutputStream o=new FileOutputStream(temp)){o.write(bytes);o.getFD().sync();}if(!temp.renameTo(target))throw new IOException("Nie udało się zapisać aktualizacji");changed=true;message="Aktualizacja pobrana. Dane zachowane.";}}catch(Exception e){message="Nie udało się sprawdzić aktualizacji: "+e.getMessage();}final String m=message;final boolean reload=changed;runOnUiThread(()->{updating=false;Toast.makeText(MainActivity.this,m,Toast.LENGTH_LONG).show();if(reload){web.clearCache(true);web.loadUrl(START);}});}).start();});}
 }
 static class HttpsURLConnectionSafe{final String url;HttpsURLConnectionSafe(String u){url=u;}byte[] read()throws IOException{javax.net.ssl.HttpsURLConnection c=(javax.net.ssl.HttpsURLConnection)new URL(url).openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(15000);c.setUseCaches(false);try{if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>5000000)throw new IOException("Za duży plik");out.write(b,0,n);}return out.toByteArray();}}finally{c.disconnect();}}}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==101&&picker!=null){picker.onReceiveValue(result==RESULT_OK&&data!=null&&data.getData()!=null?new Uri[]{data.getData()}:null);picker=null;}if(request==102){byte[] b=pending;pending=null;if(result==RESULT_OK&&data!=null&&b!=null){try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IOException();out.write(b);Toast.makeText(this,"Zapisano plik",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"Nie udało się zapisać pliku",Toast.LENGTH_LONG).show();}}}}
 @Override public void onBackPressed(){web.evaluateJavascript("(function(){const d=document.querySelector('dialog[open]');if(d){d.close();return true}return false})()",v->{if(!"true".equals(v))super.onBackPressed();});}
}