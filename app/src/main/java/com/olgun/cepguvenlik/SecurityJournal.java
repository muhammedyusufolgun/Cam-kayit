package com.olgun.cepguvenlik;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Bounded local event metadata, only while an explicitly started session is active. */
public final class SecurityJournal {
 private static final String PREF="security_journal";
 private static final int LIMIT=500;
 private SecurityJournal(){}
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
 private static JSONArray read(Context c){
  try{return new JSONArray(prefs(c).getString("events","[]"));}catch(Exception ex){return new JSONArray();}
 }
 public static synchronized void add(Context c,String type,String detail){
  try{
   JSONArray old=read(c),next=new JSONArray();
   for(int i=Math.max(0,old.length()-LIMIT+1);i<old.length();i++)next.put(old.getJSONObject(i));
   next.put(new JSONObject().put("time",System.currentTimeMillis()).put("type",type).put("detail",detail==null?"":detail));
   prefs(c).edit().putString("events",next.toString()).apply();
  }catch(Exception ex){Log.w("CepGuvenlik","Security journal write failed",ex);}
 }
 public static synchronized String[] entries(Context c){
  JSONArray rows=read(c);String[] result=new String[rows.length()];
  SimpleDateFormat fmt=new SimpleDateFormat("dd.MM.yyyy HH:mm:ss",Locale.getDefault());
  for(int i=0;i<rows.length();i++){
   JSONObject row=rows.optJSONObject(rows.length()-1-i);
   if(row==null){result[i]="Olay bilgisi okunamadı";continue;}
   String detail=row.optString("detail","");
   result[i]=fmt.format(new Date(row.optLong("time")))+"\n"+row.optString("type")+(detail.isEmpty()?"":" • "+detail);
  }
  return result;
 }
 private static String csvCell(String s){
  if(s.startsWith("=")||s.startsWith("+")||s.startsWith("-")||s.startsWith("@"))s="'"+s;
  return "\""+s.replace("\"","\"\"")+"\"";
 }
 public static synchronized String csv(Context c){
  JSONArray rows=read(c);StringBuilder out=new StringBuilder("\uFEFF\"Tarih Saat\";\"Olay\";\"Açıklama\"\r\n");
  SimpleDateFormat fmt=new SimpleDateFormat("dd.MM.yyyy HH:mm:ss",Locale.getDefault());
  for(int i=0;i<rows.length();i++){
   JSONObject row=rows.optJSONObject(i);if(row==null)continue;
   out.append(csvCell(fmt.format(new Date(row.optLong("time"))))).append(';').append(csvCell(row.optString("type"))).append(';').append(csvCell(row.optString("detail"))).append("\r\n");
  }return out.toString();
 }
 public static synchronized void clear(Context c){prefs(c).edit().remove("events").apply();}
 public static String duration(long ms){long n=Math.max(0,ms)/1000;return String.format(Locale.ROOT,"%02d:%02d:%02d",n/3600,(n/60)%60,n%60);}
}
