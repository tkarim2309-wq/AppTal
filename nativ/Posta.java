package ro.apptal.ai;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKeys;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import javax.mail.Address;
import javax.mail.Folder;
import javax.mail.Message;
import javax.mail.Session;
import javax.mail.Store;
import javax.mail.UIDFolder;
import javax.mail.internet.InternetAddress;

/** Lucruri comune pentru aplicație și pentru verificarea din fundal. */
public final class Posta {
    private Posta() { }

    static final String STARE = "apptal_fundal";

    static SharedPreferences seif(Context c) throws Exception {
        String cheie = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC);
        return EncryptedSharedPreferences.create("apptal_parole", cheie, c,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
    }

    static String parola(Context c, String email) throws Exception {
        String p = seif(c).getString(email, null);
        if (p == null) throw new Exception("Nu am parola pentru " + email + ". Adaugă contul din nou în Setări.");
        return p;
    }

    static Store conecteaza(Context c, String email, String host, int port) throws Exception {
        Properties p = new Properties();
        p.put("mail.store.protocol", "imaps");
        p.put("mail.imaps.host", host);
        p.put("mail.imaps.port", String.valueOf(port));
        p.put("mail.imaps.connectiontimeout", "20000");
        p.put("mail.imaps.timeout", "25000");
        Store s = Session.getInstance(p).getStore("imaps");
        s.connect(host, port, email, parola(c, email));
        return s;
    }

    // ---------- HTTP simplu ----------
    static String http(String metoda, String adresa, String token, String tip, String corp) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(adresa).openConnection();
        h.setRequestMethod(metoda);
        h.setConnectTimeout(20000);
        h.setReadTimeout(25000);
        if (token != null) h.setRequestProperty("Authorization", "Bearer " + token);
        if (corp != null) {
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", tip);
            try (OutputStream o = h.getOutputStream()) {
                o.write(corp.getBytes("UTF-8"));
            }
        }
        int cod = h.getResponseCode();
        InputStream in = cod >= 400 ? h.getErrorStream() : h.getInputStream();
        String text = "";
        if (in != null) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            text = b.toString("UTF-8");
        }
        if (cod >= 400) throw new Exception("Microsoft a răspuns cu eroare " + cod + ": "
                + (text.length() > 150 ? text.substring(0, 150) : text));
        return text;
    }

    /** Ia un token Microsoft nou din cel salvat (criptat) pe telefon. */
    static String msToken(Context c, String email, String clientId) throws Exception {
        if (clientId == null || clientId.isEmpty()) throw new Exception("Lipsește MS_CLIENT_ID în config.js.");
        String refresh = parola(c, email);
        String corp = "client_id=" + URLEncoder.encode(clientId, "UTF-8")
                + "&grant_type=refresh_token&refresh_token=" + URLEncoder.encode(refresh, "UTF-8")
                + "&scope=" + URLEncoder.encode("offline_access Mail.ReadWrite Mail.Send User.Read", "UTF-8");
        JSONObject r;
        try {
            r = new JSONObject(http("POST", "https://login.microsoftonline.com/common/oauth2/v2.0/token", null,
                    "application/x-www-form-urlencoded", corp));
        } catch (Exception e) {
            throw new Exception(email + ": conectarea Microsoft a expirat. Conectează-te din nou din Setări.");
        }
        String nou = r.optString("refresh_token", "");
        if (!nou.isEmpty()) seif(c).edit().putString(email, nou).apply();
        return r.getString("access_token");
    }

    /** Mailuri noi pentru un cont, de la ultima verificare. Ține minte singur unde a rămas. */
    static List<String[]> noi(Context c, JSONObject cont, String clientId) throws Exception {
        String email = cont.getString("email");
        SharedPreferences st = c.getSharedPreferences(STARE, Context.MODE_PRIVATE);
        List<String[]> rez = new ArrayList<>();
        if (cont.optBoolean("ms", false)) {
            String ultim = st.getString("ms_" + email, "");
            String token = msToken(c, email, clientId);
            JSONArray v = new JSONObject(http("GET", "https://graph.microsoft.com/v1.0/me/mailFolders/inbox/messages"
                    + "?$top=10&$select=from,subject,receivedDateTime&$orderby=receivedDateTime%20desc",
                    token, null, null)).getJSONArray("value");
            String maxim = ultim;
            for (int i = 0; i < v.length(); i++) {
                JSONObject m = v.getJSONObject(i);
                String d = m.optString("receivedDateTime", "");
                if (d.compareTo(maxim) > 0) maxim = d;
                if (!ultim.isEmpty() && d.compareTo(ultim) > 0) {
                    JSONObject de = m.optJSONObject("from");
                    JSONObject ea = de == null ? null : de.optJSONObject("emailAddress");
                    String nume = ea == null ? "" : ea.optString("name", ea.optString("address", ""));
                    rez.add(new String[]{nume, m.optString("subject", "(fără subiect)")});
                }
            }
            st.edit().putString("ms_" + email, maxim).apply();
            return rez;
        }
        long dupa = st.getLong("uid_" + email, 0);
        Store s = conecteaza(c, email, cont.getString("imapHost"), cont.optInt("imapPort", 993));
        Folder f = s.getFolder("INBOX");
        f.open(Folder.READ_ONLY);
        UIDFolder u = (UIDFolder) f;
        long maxim = dupa;
        int total = f.getMessageCount();
        for (int i = total; i >= 1 && i > total - 10; i--) {
            Message m = f.getMessage(i);
            long uid = u.getUID(m);
            maxim = Math.max(maxim, uid);
            if (dupa == 0 || uid <= dupa) break;
            Address[] de = m.getFrom();
            String nume = "";
            if (de != null && de.length > 0 && de[0] instanceof InternetAddress) {
                InternetAddress a = (InternetAddress) de[0];
                nume = a.getPersonal() != null ? a.getPersonal() : String.valueOf(a.getAddress());
            }
            rez.add(new String[]{nume, m.getSubject() == null ? "(fără subiect)" : m.getSubject()});
        }
        f.close(false);
        s.close();
        st.edit().putLong("uid_" + email, maxim).apply();
        return rez;
    }
}
