package cn.wanfeng.music;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.*;

final class Account {
    private static final String ALIAS="wanfeng.netease";
    private final SharedPreferences prefs;
    private volatile String active;
    volatile String nickname="",userId="",membership="";
    volatile boolean invalid;

    Account(Context context) {
        prefs=context.getSharedPreferences("account",Context.MODE_PRIVATE);
        // MediaPlayer also uses the process CookieHandler. Never give it a login session.
        CookieHandler.setDefault(new CookieManager(null,CookiePolicy.ACCEPT_NONE));
    }
    static final String[] NET_LEVELS={"standard","higher","exhigh","lossless"}, MIGU_LEVELS={"PQ","HQ","SQ"};
    static final String[] NET_LABELS={"标准","较高","极高","无损"}, MIGU_LABELS={"普通","高清","无损"};
    int selected(boolean mg) {return prefs.getInt(mg?"mgQuality":"neQuality",0);}
    void select(boolean mg,int at) {prefs.edit().putInt(mg?"mgQuality":"neQuality",at).apply();}
    String quality(Song song) {
        boolean mg=Song.MG.equals(song.source);
        return (mg?MIGU_LEVELS:NET_LEVELS)[selected(mg)];
    }
    boolean saved() {return prefs.contains("session");}

    private static SecretKey key() throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if(store.containsAlias(ALIAS)) return (SecretKey)store.getKey(ALIAS,null);
        KeyGenerator generator=KeyGenerator.getInstance("AES","AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
    static String seal(String header) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,key());
        return Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+"."+
                Base64.encodeToString(cipher.doFinal(header.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
    }
    synchronized String header() {
        if(invalid || !saved()) return "";
        if(active!=null) return active;
        try {
            String[] parts=prefs.getString("session","").split("\\.",2);
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
            active=new String(cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),StandardCharsets.UTF_8);
            return active;
        } catch(Exception e){invalid=true;return "";}
    }
    synchronized boolean accept(Check result) {
        if(result.code!=803 || result.encrypted.isEmpty()) return false;
        if(!prefs.edit().putString("session",result.encrypted).commit()) {forget();return false;}
        active=null;invalid=false;nickname=userId=membership="";
        return true;
    }
    synchronized String forget() {
        String old=active;
        active=null;invalid=false;nickname=userId=membership="";
        prefs.edit().remove("session").commit();
        return old==null?"":old;
    }
    static String cookies(List<String> values) {
        String token="",csrf="";
        for(String line:values) {
            String[] pair=line.split(";",2)[0].trim().split("=",2);
            if(pair.length!=2 || "null".equalsIgnoreCase(pair[1]) || "deleted".equalsIgnoreCase(pair[1]) ||
                    !pair[1].matches("[a-zA-Z0-9%_~.+=/-]{1,8192}")) continue;
            if("MUSIC_U".equals(pair[0])) token=pair[1];
            if("__csrf".equals(pair[0])) csrf=pair[1];
        }
        return token.isEmpty()?"":"MUSIC_U="+token+(csrf.isEmpty()?"":"; __csrf="+csrf);
    }

    private static JSONObject request(String path,String header,List<String> received) throws Exception {
        URL url=new URL("https://music.163.com/api/"+path);
        HttpURLConnection conn=Catalog.connection(url);
        conn.setUseCaches(false);
        conn.setRequestProperty("Cache-Control","no-store");
        if(!header.isEmpty()) conn.setRequestProperty("Cookie",header);
        try {
            if(path.equals("logout")) {
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type","application/x-www-form-urlencoded");
                String csrf=header.contains("; __csrf=")?header.substring(header.indexOf("; __csrf=")+9):"";
                try(OutputStream out=conn.getOutputStream()){
                    out.write(("csrf_token="+URLEncoder.encode(csrf,"UTF-8")).getBytes(StandardCharsets.UTF_8));
                }
            }
            // Session requests never follow redirects. Only the fixed API origin receives the header.
            if(conn.getResponseCode()!=200) throw new IOException("网易云请求失败");
            if(received!=null) for(Map.Entry<String,List<String>> h:conn.getHeaderFields().entrySet())
                if("Set-Cookie".equalsIgnoreCase(h.getKey())) received.addAll(h.getValue());
            return new JSONObject(new String(Catalog.read(conn.getInputStream(),8*1024*1024),StandardCharsets.UTF_8));
        } finally {conn.disconnect();}
    }
    JSONObject get(String path) throws Exception {return request(path,header(),null);}
    static void logout(String old) throws Exception {if(!old.isEmpty()) request("logout",old,null);}
    static String qrKey() throws Exception {
        String key=request("login/qrcode/unikey?type=3&timestamp="+System.currentTimeMillis(),"",null).optString("unikey","");
        if(!key.matches("[0-9a-zA-Z_-]{16,128}")) throw new IOException("二维码不可用");
        return key;
    }
    static final class Check {
        final int code;
        final String encrypted;
        Check(int code,String encrypted){this.code=code;this.encrypted=encrypted;}
    }
    static Check check(String key) throws Exception {
        if(!key.matches("[0-9a-zA-Z_-]{16,128}")) throw new IOException("二维码无效");
        List<String> received=new ArrayList<>();
        int code=request("login/qrcode/client/login?type=3&key="+key+"&timestamp="+System.currentTimeMillis(),"",received).optInt("code");
        String token=code==803?cookies(received):"";
        return new Check(code,token.isEmpty()?"":seal(token));
    }
    void refresh() throws Exception {
        invalid=false;
        String token=header();
        if(token.isEmpty()) return;
        JSONObject data=request("w/nuser/account/get?timestamp="+System.currentTimeMillis(),token,null);
        profile(token,data);
    }
    void profile(String token,JSONObject data) throws IOException {
        int code=data.optInt("code");
        if(code!=200 && code!=301 && code!=302) throw new IOException("暂时无法验证");
        JSONObject p=data.optJSONObject("profile");
        synchronized(this) {
            if(token!=active) return;
            invalid=code!=200 || p==null || !Song.str(p,"userId").matches("[0-9]{1,24}");
            nickname=invalid?"":Song.str(p,"nickname");
            userId=invalid?"":Song.str(p,"userId");
            membership=invalid?"":p.optInt("vipType")>0?"会员账号":p.isNull("vipType")?"已登录":"普通账号";
        }
    }
}
