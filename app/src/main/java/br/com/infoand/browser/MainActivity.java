package br.com.infoand.browser;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.inputmethod.EditorInfo;
import android.content.SharedPreferences;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
 private static final String DEFAULT_API_BASE="https://137.131.202.180:3461";
 private static final int NAVY=Color.rgb(20,34,53), CYAN=Color.rgb(40,197,216), LIME=Color.rgb(182,237,103), ORANGE=Color.rgb(255,165,65);
 private final ExecutorService io=Executors.newSingleThreadExecutor();
 private SharedPreferences prefs;
 private EditText address;
 private ImageView viewport;
 private Bitmap currentScreenshot;
 private TextView status;
 private String base="";
 private float downX,downY;
 private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
 private GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 private Button button(String s,int color,int fg){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(fg);b.setTextSize(20);b.setTypeface(null,1);b.setPadding(0,0,0,0);b.setMinWidth(0);b.setMinimumWidth(0);b.setBackground(bg(color,10));return b;}
 @Override public void onCreate(Bundle state){super.onCreate(state);prefs=getSharedPreferences("infoand-browser",MODE_PRIVATE);base=DEFAULT_API_BASE;prefs.edit().putString("server",DEFAULT_API_BASE).apply();buildUi();}
 private void buildUi(){
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(Color.WHITE);
  LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);head.setPadding(dp(9),dp(5),dp(9),dp(5));head.setBackgroundColor(NAVY);
  TextView title=new TextView(this);SpannableString brand=new SpannableString("InfoAND Browser");brand.setSpan(new ForegroundColorSpan(ORANGE),8,15,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);title.setText(brand);title.setTextColor(Color.WHITE);title.setTextSize(19);title.setTypeface(null,1);
  head.addView(title,new LinearLayout.LayoutParams(0,dp(44),1));
  Button back=button("‹",NAVY,Color.WHITE),reload=button("↻",NAVY,Color.WHITE),home=button("⌂",NAVY,Color.WHITE),more=button("⋮",NAVY,Color.WHITE);
  for(Button b:new Button[]{back,reload,home,more}){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(44),dp(44));p.leftMargin=dp(3);head.addView(b,p);}
  back.setOnClickListener(v->post("/api/browser/back",new JSONObject()));
  reload.setOnClickListener(v->post("/api/browser/reload",new JSONObject()));
  home.setOnClickListener(v->goHome());
  more.setOnClickListener(v->showMenu(more));
  root.addView(head);
  LinearLayout bar=new LinearLayout(this);bar.setPadding(dp(8),dp(7),dp(8),dp(7));
  address=new EditText(this);address.setSingleLine(true);address.setTextSize(15);address.setHint("Pesquisar ou digitar endereço");address.setImeOptions(EditorInfo.IME_ACTION_GO);address.setPadding(dp(12),0,dp(12),0);address.setBackground(bg(Color.rgb(244,247,249),12));
  bar.addView(address,new LinearLayout.LayoutParams(-1,dp(44)));
  address.setOnEditorActionListener((v,a,e)->{if(a==EditorInfo.IME_ACTION_GO){navigate();return true;}return false;});root.addView(bar);
  FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(Color.rgb(238,242,245));viewport=new ImageView(this);viewport.setScaleType(ImageView.ScaleType.FIT_CENTER);viewport.setBackgroundColor(Color.WHITE);frame.addView(viewport,new FrameLayout.LayoutParams(-1,-1));
  viewport.setOnTouchListener((v,e)->{if(e.getAction()==MotionEvent.ACTION_DOWN){downX=e.getX();downY=e.getY();return true;}if(e.getAction()==MotionEvent.ACTION_UP){float dx=e.getX()-downX,dy=e.getY()-downY;float scale=imageScale();if(scale<=0)return true;if(Math.abs(dx)>dp(35)||Math.abs(dy)>dp(35)){post("/api/browser/scroll",pair("deltaX",Math.round(-dx/scale),"deltaY",Math.round(-dy/scale)));}else{int[] point=pagePoint(e.getX(),e.getY());if(point!=null)post("/api/browser/click",pair("x",point[0],"y",point[1]));}return true;}return true;});
  root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
  status=new TextView(this);status.setText(prefs.getString("session_token","").isEmpty()?"Token de sessão não configurado":"InfoAND Browser · Lightpanda");status.setTextColor(NAVY);status.setTextSize(11);status.setPadding(dp(12),dp(6),dp(12),dp(6));status.setBackgroundColor(Color.rgb(246,249,250));root.addView(status);
  setContentView(root);
 }
 private void showMenu(android.view.View anchor){
  android.widget.PopupMenu menu=new android.widget.PopupMenu(this,anchor);
  menu.getMenu().add(0,1,0,"Início");
  menu.getMenu().add(0,2,1,"Atalhos");
  menu.getMenu().add(0,3,2,"Adicionar aos favoritos");
  menu.getMenu().add(0,4,3,"Favoritos");
  menu.getMenu().add(0,5,4,"Histórico");
  menu.getMenu().add(0,6,5,prefs.getBoolean("private_mode",false)?"Desativar navegação privada":"Navegação privada");
  menu.getMenu().add(0,7,6,"Limpar histórico e dados locais");
  menu.getMenu().add(0,8,7,"Configurações");
  menu.getMenu().add(0,9,8,"Voltar");
  menu.getMenu().add(0,10,9,"Avançar");
  menu.getMenu().add(0,11,10,"Recarregar página");
  menu.getMenu().add(0,12,11,"Atualizar captura");
  menu.getMenu().add(0,13,12,"Testar conexão");
  menu.setOnMenuItemClickListener(item->{switch(item.getItemId()){
   case 1:goHome();return true;
   case 2:showShortcuts();return true;
   case 3:addFavorite();return true;
   case 4:showSavedList("Favoritos","favorites");return true;
   case 5:showSavedList("Histórico","history");return true;
   case 6:boolean on=!prefs.getBoolean("private_mode",false);prefs.edit().putBoolean("private_mode",on).apply();toast(on?"Navegação privada ativada: o histórico local não será salvo.":"Navegação privada desativada.");return true;
   case 7:clearLocalData();return true;
   case 8:showSettings();return true;
   case 9:post("/api/browser/back",new JSONObject());return true;
   case 10:post("/api/browser/forward",new JSONObject());return true;
   case 11:post("/api/browser/reload",new JSONObject());return true;
   case 12:loadScreenshot();return true;
   case 13:testConnection();return true;
  }return false;});
  menu.show();
 }
 private void showShortcuts(){String[] names={"Google","InfoAND","YouTube"};String[] urls={"https://www.google.com","https://infoand.com.br","https://m.youtube.com"};new android.app.AlertDialog.Builder(this).setTitle("Atalhos").setItems(names,(d,w)->openUrl(urls[w])).show();}
 private void showSettings(){String[] items={"Conexão com o motor Lightpanda","Sobre o navegador"};new android.app.AlertDialog.Builder(this).setTitle("Configurações").setItems(items,(d,w)->{if(w==0)serverDialog();else new android.app.AlertDialog.Builder(this).setTitle("InfoAND Browser").setMessage("Cliente Android nativo para o motor remoto Lightpanda. Não utiliza Chromium, WebView ou Gecko.").setPositiveButton("OK",null).show();}).show();}
 private void addFavorite(){String u=address.getText().toString().trim();if(u.isEmpty()){toast("Nenhum endereço para favoritar.");return;}JSONArray a=getArray("favorites");for(int i=0;i<a.length();i++)if(u.equals(a.optString(i))){toast("Este endereço já está nos favoritos.");return;}a.put(u);prefs.edit().putString("favorites",a.toString()).apply();toast("Adicionado aos favoritos.");}
 private void showSavedList(String title,String key){JSONArray a=getArray(key);if(a.length()==0){toast(title+" vazio.");return;}String[] values=new String[a.length()];for(int i=0;i<a.length();i++)values[i]=a.optString(i);new android.app.AlertDialog.Builder(this).setTitle(title).setItems(values,(d,w)->openUrl(values[w])).setNegativeButton("Fechar",null).show();}
 private JSONArray getArray(String key){try{return new JSONArray(prefs.getString(key,"[]"));}catch(Exception e){return new JSONArray();}}
 private void saveHistory(String u){if(prefs.getBoolean("private_mode",false))return;JSONArray old=getArray("history"),next=new JSONArray();next.put(u);for(int i=0;i<old.length()&&i<99;i++)if(!u.equals(old.optString(i)))next.put(old.optString(i));prefs.edit().putString("history",next.toString()).apply();}
 private void clearLocalData(){new android.app.AlertDialog.Builder(this).setTitle("Limpar dados").setMessage("Apagar histórico, favoritos e último endereço salvos neste aparelho? Cookies e dados de sessão do motor remoto ainda não estão conectados a esta ação.").setNegativeButton("Cancelar",null).setPositiveButton("Limpar",(d,w)->{prefs.edit().remove("history").remove("favorites").remove("last_url").apply();address.setText("");toast("Dados locais apagados.");}).show();}
 private void goHome(){openUrl("https://www.google.com");}
 private void openUrl(String u){address.setText(u);navigate();}
 private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
 private JSONObject pair(String a,Object x,String b,Object y){JSONObject o=new JSONObject();try{o.put(a,x);o.put(b,y);}catch(Exception ignored){}return o;}
 private boolean ready(){
  if(base.isEmpty())base=DEFAULT_API_BASE;
  if(prefs.getString("session_token","").trim().isEmpty()){status.setText("Informe o token de sessão em ⋮ > Configurações.");return false;}
  return true;
 }
 private void serverDialog(){
  EditText token=new EditText(this);token.setSingleLine(true);token.setHint("Token de sessão");token.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);token.setText(prefs.getString("session_token",""));
  LinearLayout fields=new LinearLayout(this);fields.setOrientation(1);fields.setPadding(dp(8),dp(4),dp(8),dp(4));fields.addView(token);
  new android.app.AlertDialog.Builder(this).setTitle("Conexão Lightpanda").setMessage("Servidor InfoAND seguro: 137.131.202.180. Informe somente o token de sessão. Não há login, cadastro ou configuração de domínio; a porta interna 3460 permanece fechada para a internet.").setView(fields).setNegativeButton("Cancelar",null).setPositiveButton("Salvar",(dialog,which)->{String sessionToken=token.getText().toString().trim();prefs.edit().putString("server",DEFAULT_API_BASE).putString("session_token",sessionToken).apply();base=DEFAULT_API_BASE;status.setText(sessionToken.isEmpty()?"Token não configurado":"InfoAND Browser · Lightpanda");}).show();
 }
 private String endpoint(String path){return base+path;}
 private void configureTls(javax.net.ssl.HttpsURLConnection connection)throws Exception{
  java.security.cert.CertificateFactory factory=java.security.cert.CertificateFactory.getInstance("X.509");
  java.io.InputStream input=getResources().openRawResource(R.raw.infoand_browser_cert);
  java.security.cert.Certificate certificate;
  try{certificate=factory.generateCertificate(input);}finally{input.close();}
  java.security.KeyStore store=java.security.KeyStore.getInstance(java.security.KeyStore.getDefaultType());
  store.load(null);store.setCertificateEntry("infoand-browser-api",certificate);
  javax.net.ssl.TrustManagerFactory managers=javax.net.ssl.TrustManagerFactory.getInstance(javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm());
  managers.init(store);
  javax.net.ssl.SSLContext context=javax.net.ssl.SSLContext.getInstance("TLS");
  context.init(null,managers.getTrustManagers(),new java.security.SecureRandom());
  connection.setSSLSocketFactory(context.getSocketFactory());
 }
 private void testConnection(){
  if(!ready())return;status.setText("Verificando conexão com Lightpanda…");
  io.execute(()->{HttpURLConnection c=null;try{
   c=(HttpURLConnection)new URL(endpoint("/api/status")).openConnection();
   if(c instanceof javax.net.ssl.HttpsURLConnection)configureTls((javax.net.ssl.HttpsURLConnection)c);
   c.setConnectTimeout(8000);c.setReadTimeout(12000);c.setRequestProperty("Authorization","Bearer "+prefs.getString("session_token",""));
   int code=c.getResponseCode();String body=read(code<400?c.getInputStream():c.getErrorStream());
   JSONObject data=new JSONObject(body);JSONObject engine=data.optJSONObject("engine");
   boolean available=code>=200&&code<300&&engine!=null&&engine.optBoolean("available",false);
   String message=available?"Conectado ao motor Lightpanda":"API respondeu, mas o motor Lightpanda não está disponível";
   if(code==401)message="Token de sessão recusado (HTTP 401)";else if(code>=400)message="Falha na API (HTTP "+code+")";
   final String result=message;runOnUiThread(()->status.setText(result));
  }catch(Exception e){String message="Falha de conexão: "+e.getMessage();runOnUiThread(()->status.setText(message));}
  finally{if(c!=null)c.disconnect();}});
 }
 private void navigate(){if(!ready())return;String u=address.getText().toString().trim();if(u.isEmpty())return;try{if(!u.contains("://")){if(u.contains(" ")||!u.contains("."))u="https://www.google.com/search?q="+URLEncoder.encode(u,"UTF-8");else u="https://"+u;}}catch(Exception ignored){}address.setText(u);JSONObject o=new JSONObject();try{o.put("url",u);}catch(Exception ignored){}saveHistory(u);prefs.edit().putString("last_url",u).apply();post("/api/browser/navigate",o);}
 private void post(String path,JSONObject body){if(!ready())return;status.setText("Conectando…");io.execute(()->{HttpURLConnection c=null;try{c=(HttpURLConnection)new URL(endpoint(path)).openConnection();if(c instanceof javax.net.ssl.HttpsURLConnection)configureTls((javax.net.ssl.HttpsURLConnection)c);c.setRequestMethod("POST");c.setConnectTimeout(8000);c.setReadTimeout(12000);c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json; charset=utf-8");String sessionToken=prefs.getString("session_token","");if(!sessionToken.isEmpty())c.setRequestProperty("Authorization","Bearer "+sessionToken);c.getOutputStream().write(body.toString().getBytes(StandardCharsets.UTF_8));int code=c.getResponseCode();String res=read(code<400?c.getInputStream():c.getErrorStream());runOnUiThread(()->status.setText(code>=200&&code<300?"Lightpanda · comando enviado":"Erro HTTP "+code+": "+res));if(code>=200&&code<300)loadScreenshot();}catch(Exception e){runOnUiThread(()->status.setText("Falha de conexão: "+e.getMessage()));}finally{if(c!=null)c.disconnect();}});}
 private float imageScale(){if(currentScreenshot==null||viewport.getWidth()==0||viewport.getHeight()==0)return 0;return Math.min((float)viewport.getWidth()/currentScreenshot.getWidth(),(float)viewport.getHeight()/currentScreenshot.getHeight());}
 private int[] pagePoint(float x,float y){float scale=imageScale();if(scale<=0)return null;float left=(viewport.getWidth()-currentScreenshot.getWidth()*scale)/2f;float top=(viewport.getHeight()-currentScreenshot.getHeight()*scale)/2f;float px=(x-left)/scale,py=(y-top)/scale;if(px<0||py<0||px>=currentScreenshot.getWidth()||py>=currentScreenshot.getHeight())return null;return new int[]{Math.round(px),Math.round(py)};}
 private void loadScreenshot(){if(!ready())return;io.execute(()->{HttpURLConnection c=null;try{c=(HttpURLConnection)new URL(endpoint("/api/browser/screenshot")).openConnection();if(c instanceof javax.net.ssl.HttpsURLConnection)configureTls((javax.net.ssl.HttpsURLConnection)c);String sessionToken=prefs.getString("session_token","");if(!sessionToken.isEmpty())c.setRequestProperty("Authorization","Bearer "+sessionToken);c.setConnectTimeout(8000);c.setReadTimeout(15000);int code=c.getResponseCode();if(code>=400)throw new IOException("HTTP "+code+" "+read(c.getErrorStream()));JSONObject obj=new JSONObject(read(c.getInputStream()));String encoded=findImage(obj);if(encoded==null)throw new IOException("JSON sem imagem base64 reconhecida");byte[] bytes=android.util.Base64.decode(encoded,android.util.Base64.DEFAULT);Bitmap bmp=BitmapFactory.decodeByteArray(bytes,0,bytes.length);if(bmp==null)throw new IOException("Imagem inválida");runOnUiThread(()->{currentScreenshot=bmp;viewport.setImageBitmap(bmp);status.setText("Lightpanda · captura atualizada");});}catch(Exception e){runOnUiThread(()->status.setText("Captura indisponível: "+e.getMessage()));}finally{if(c!=null)c.disconnect();}});}
 private String findImage(JSONObject o){String[] keys={"screenshot","image","base64","data","jpeg","png"};for(String k:keys){Object v=o.opt(k);if(v instanceof String&&((String)v).length()>100)return (String)v;if(v instanceof JSONObject){String s=findImage((JSONObject)v);if(s!=null)return s;}}return null;}
 private String read(InputStream in)throws Exception{if(in==null)return "";ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return new String(out.toByteArray(),StandardCharsets.UTF_8);}
 @Override protected void onDestroy(){super.onDestroy();io.shutdownNow();}
}