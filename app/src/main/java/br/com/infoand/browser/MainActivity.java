package br.com.infoand.browser;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.inputmethod.EditorInfo;
import android.content.SharedPreferences;
import android.widget.*;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
 private static final int NAVY=Color.rgb(20,34,53), CYAN=Color.rgb(40,197,216), LIME=Color.rgb(182,237,103);
 private final ExecutorService io=Executors.newSingleThreadExecutor();
 private SharedPreferences prefs;
 private EditText address;
 private ImageView viewport;
 private TextView status;
 private String base="";
 private float downX,downY;
 private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
 private GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 private Button button(String s,int color,int fg){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(fg);b.setTextSize(14);b.setBackground(bg(color,10));return b;}
 @Override public void onCreate(Bundle state){super.onCreate(state);prefs=getSharedPreferences("infoand-browser",MODE_PRIVATE);base=prefs.getString("server","");buildUi();}
 private void buildUi(){
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(Color.WHITE);
  LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);head.setPadding(dp(14),dp(8),dp(14),dp(8));head.setBackgroundColor(NAVY);
  TextView title=new TextView(this);title.setText("InfoAND Browser");title.setTextColor(Color.WHITE);title.setTextSize(20);title.setTypeface(null,1);head.addView(title,new LinearLayout.LayoutParams(0,dp(44),1));
  Button cfg=button("Servidor",CYAN,NAVY);head.addView(cfg);cfg.setOnClickListener(v->serverDialog());root.addView(head);
  LinearLayout bar=new LinearLayout(this);bar.setPadding(dp(8),dp(8),dp(8),dp(5));
  address=new EditText(this);address.setSingleLine(true);address.setTextSize(15);address.setHint("Pesquisar ou digitar endereço");address.setImeOptions(EditorInfo.IME_ACTION_GO);address.setPadding(dp(12),0,dp(12),0);address.setBackground(bg(Color.rgb(244,247,249),12));
  bar.addView(address,new LinearLayout.LayoutParams(0,dp(46),1));Button go=button("Ir",CYAN,NAVY);LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(dp(56),dp(44));gp.leftMargin=dp(6);bar.addView(go,gp);
  go.setOnClickListener(v->navigate());address.setOnEditorActionListener((v,a,e)->{if(a==EditorInfo.IME_ACTION_GO){navigate();return true;}return false;});root.addView(bar);
  LinearLayout actions=new LinearLayout(this);actions.setPadding(dp(7),0,dp(7),dp(6));
  Button back=button("Voltar",NAVY,Color.WHITE),reload=button("Recarregar",NAVY,Color.WHITE),screen=button("Tela",NAVY,Color.WHITE),clear=button("Limpar",LIME,NAVY);
  for(Button b:new Button[]{back,reload,screen,clear}){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(40),1);p.setMargins(dp(3),0,dp(3),0);actions.addView(b,p);}
  back.setOnClickListener(v->post("/api/browser/back",new JSONObject()));reload.setOnClickListener(v->post("/api/browser/reload",new JSONObject()));screen.setOnClickListener(v->loadScreenshot());clear.setOnClickListener(v->clearHistory());root.addView(actions);
  FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(Color.rgb(238,242,245));viewport=new ImageView(this);viewport.setScaleType(ImageView.ScaleType.FIT_CENTER);viewport.setBackgroundColor(Color.WHITE);frame.addView(viewport,new FrameLayout.LayoutParams(-1,-1));
  viewport.setOnTouchListener((v,e)->{if(e.getAction()==MotionEvent.ACTION_DOWN){downX=e.getX();downY=e.getY();return true;}if(e.getAction()==MotionEvent.ACTION_UP){float dx=e.getX()-downX,dy=e.getY()-downY;if(Math.abs(dx)>dp(35)||Math.abs(dy)>dp(35))post("/api/browser/scroll",pair("deltaX",(int)-dx,"deltaY",(int)-dy));else post("/api/browser/click",pair("x",(int)e.getX(),"y",(int)e.getY()));return true;}return true;});
  root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));status=new TextView(this);status.setText(base.isEmpty()?"Configure o servidor Lightpanda em Servidor":"Servidor: "+base);status.setTextColor(NAVY);status.setTextSize(12);status.setPadding(dp(12),dp(7),dp(12),dp(7));status.setBackgroundColor(Color.rgb(246,249,250));root.addView(status);setContentView(root);
 }
 private JSONObject pair(String a,Object x,String b,Object y){JSONObject o=new JSONObject();try{o.put(a,x);o.put(b,y);}catch(Exception ignored){}return o;}
 private boolean ready(){if(base.isEmpty()){serverDialog();return false;}return true;}
 private void serverDialog(){EditText f=new EditText(this);f.setSingleLine(true);f.setHint("https://seu-dominio/browser");f.setText(base);new android.app.AlertDialog.Builder(this).setTitle("Servidor remoto InfoAND").setMessage("Informe a URL HTTPS publicada para a API. Não exponha a porta interna 3460.").setView(f).setNegativeButton("Cancelar",null).setPositiveButton("Salvar",(dialog,which)->{base=f.getText().toString().trim().replaceAll("/+$","");prefs.edit().putString("server",base).apply();status.setText(base.isEmpty()?"Servidor não configurado":"Servidor salvo: "+base);}).show();}
 private String endpoint(String path){return base+path;}
 private void navigate(){if(!ready())return;String u=address.getText().toString().trim();if(u.isEmpty())return;try{if(!u.contains("://")){if(u.contains(" ")||!u.contains("."))u="https://www.google.com/search?q="+URLEncoder.encode(u,"UTF-8");else u="https://"+u;}}catch(Exception ignored){}address.setText(u);JSONObject o=new JSONObject();try{o.put("url",u);}catch(Exception ignored){}post("/api/browser/navigate",o);prefs.edit().putString("last_url",u).apply();viewport.postDelayed(this::loadScreenshot,1800);}
 private void post(String path,JSONObject body){if(!ready())return;status.setText("Enviando comando…");io.execute(()->{HttpURLConnection c=null;try{c=(HttpURLConnection)new URL(endpoint(path)).openConnection();c.setRequestMethod("POST");c.setConnectTimeout(8000);c.setReadTimeout(12000);c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json; charset=utf-8");c.getOutputStream().write(body.toString().getBytes(StandardCharsets.UTF_8));int code=c.getResponseCode();String res=read(code<400?c.getInputStream():c.getErrorStream());runOnUiThread(()->status.setText(code>=200&&code<300?"Comando enviado":"Erro HTTP "+code+": "+res));}catch(Exception e){runOnUiThread(()->status.setText("Falha de conexão: "+e.getMessage()));}finally{if(c!=null)c.disconnect();}});}
 private void loadScreenshot(){if(!ready())return;io.execute(()->{HttpURLConnection c=null;try{c=(HttpURLConnection)new URL(endpoint("/api/browser/screenshot")).openConnection();c.setConnectTimeout(8000);c.setReadTimeout(15000);int code=c.getResponseCode();if(code>=400)throw new IOException("HTTP "+code+" "+read(c.getErrorStream()));JSONObject obj=new JSONObject(read(c.getInputStream()));String encoded=findImage(obj);if(encoded==null)throw new IOException("JSON sem imagem base64 reconhecida");byte[] bytes=android.util.Base64.decode(encoded,android.util.Base64.DEFAULT);Bitmap bmp=BitmapFactory.decodeByteArray(bytes,0,bytes.length);if(bmp==null)throw new IOException("Imagem inválida");runOnUiThread(()->{viewport.setImageBitmap(bmp);status.setText("Lightpanda · captura atualizada");});}catch(Exception e){runOnUiThread(()->status.setText("Captura indisponível: "+e.getMessage()));}finally{if(c!=null)c.disconnect();}});}
 private String findImage(JSONObject o){String[] keys={"screenshot","image","base64","data","jpeg","png"};for(String k:keys){Object v=o.opt(k);if(v instanceof String&&((String)v).length()>100)return (String)v;if(v instanceof JSONObject){String s=findImage((JSONObject)v);if(s!=null)return s;}}return null;}
 private String read(InputStream in)throws Exception{if(in==null)return "";ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return new String(out.toByteArray(),StandardCharsets.UTF_8);}
 private void clearHistory(){new android.app.AlertDialog.Builder(this).setTitle("Limpar dados").setMessage("Apagar o último endereço armazenado localmente?").setNegativeButton("Cancelar",null).setPositiveButton("Limpar",(d,w)->{prefs.edit().remove("last_url").apply();address.setText("");status.setText("Dados locais limpos");}).show();}
 @Override protected void onDestroy(){super.onDestroy();io.shutdownNow();}
}
