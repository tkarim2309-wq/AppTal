package ro.apptal.ai;

import android.content.Context;
import android.content.SharedPreferences;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.util.Date;
import java.util.Properties;

import javax.mail.Address;
import javax.mail.BodyPart;
import javax.mail.Flags;
import javax.mail.Folder;
import javax.mail.Message;
import javax.mail.Multipart;
import javax.mail.Part;
import javax.mail.Session;
import javax.mail.Store;
import javax.mail.Transport;
import javax.mail.UIDFolder;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;

/** Citește, trimite și verifică emailuri (IMAP/SMTP). Parolele stau criptate pe telefon. */
@CapacitorPlugin(name = "Email")
public class EmailPlugin extends Plugin {

    private SharedPreferences seif() throws Exception {
        return Posta.seif(getContext());
    }

    private String parola(String email) throws Exception {
        return Posta.parola(getContext(), email);
    }

    private void inFundal(PluginCall call, Lucru lucru) {
        new Thread(() -> {
            try {
                call.resolve(lucru.fa());
            } catch (javax.mail.AuthenticationFailedException e) {
                call.reject("Email sau parolă greșită (pentru Gmail/Yahoo trebuie parola de aplicație).");
            } catch (Exception e) {
                String m = e.getMessage();
                call.reject(m == null ? e.toString() : m);
            }
        }).start();
    }

    private interface Lucru {
        JSObject fa() throws Exception;
    }

    private Store conecteaza(String email, String host, int port) throws Exception {
        return Posta.conecteaza(getContext(), email, host, port);
    }

    private Session sesiuneSmtp(String host, int port) {
        Properties p = new Properties();
        p.put("mail.smtp.host", host);
        p.put("mail.smtp.port", String.valueOf(port));
        p.put("mail.smtp.auth", "true");
        p.put("mail.smtp.connectiontimeout", "20000");
        p.put("mail.smtp.timeout", "25000");
        if (port == 465) p.put("mail.smtp.ssl.enable", "true");
        else p.put("mail.smtp.starttls.enable", "true");
        return Session.getInstance(p);
    }

    // ---------- text din email ----------
    private String text(Part p) throws Exception {
        if (p.isMimeType("text/plain")) return String.valueOf(p.getContent());
        if (p.isMimeType("text/html")) {
            return String.valueOf(p.getContent())
                    .replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>", " ")
                    .replaceAll("(?i)<br\\s*/?>|</p>|</div>", "\n")
                    .replaceAll("<[^>]+>", " ")
                    .replace("&nbsp;", " ").replace("&amp;", "&");
        }
        if (p.isMimeType("multipart/alternative")) {
            Multipart mp = (Multipart) p.getContent();
            String html = null;
            for (int i = 0; i < mp.getCount(); i++) {
                BodyPart bp = mp.getBodyPart(i);
                if (bp.isMimeType("text/plain")) return text(bp);
                if (html == null) html = text(bp);
            }
            return html == null ? "" : html;
        }
        if (p.isMimeType("multipart/*")) {
            Multipart mp = (Multipart) p.getContent();
            for (int i = 0; i < mp.getCount(); i++) {
                String t = text(mp.getBodyPart(i));
                if (t != null && !t.trim().isEmpty()) return t;
            }
        }
        return "";
    }

    private JSObject descrie(Message m, long uid, boolean cuText) throws Exception {
        JSObject o = new JSObject();
        o.put("id", String.valueOf(uid));
        Address[] de = m.getFrom();
        String nume = "", adresa = "";
        if (de != null && de.length > 0 && de[0] instanceof InternetAddress) {
            InternetAddress a = (InternetAddress) de[0];
            adresa = a.getAddress() == null ? "" : a.getAddress().toLowerCase();
            nume = a.getPersonal() == null ? adresa : a.getPersonal();
        }
        o.put("nume", nume);
        o.put("adresa", adresa);
        o.put("subiect", m.getSubject() == null ? "(fără subiect)" : m.getSubject());
        Date d = m.getSentDate() != null ? m.getSentDate() : m.getReceivedDate();
        o.put("data", d == null ? 0 : d.getTime());
        o.put("citit", m.isSet(Flags.Flag.SEEN));
        String[] mid = m.getHeader("Message-ID");
        String[] refs = m.getHeader("References");
        o.put("messageId", mid != null && mid.length > 0 ? mid[0] : "");
        o.put("references", refs != null && refs.length > 0 ? refs[0] : "");
        if (cuText) {
            String t = text(m).replaceAll("[ \\t]+", " ").replaceAll("\\n\\s*\\n+", "\n\n").trim();
            o.put("text", t.length() > 4000 ? t.substring(0, 4000) : t);
        }
        return o;
    }

    // ---------- metode apelate din aplicație ----------
    @PluginMethod
    public void salveazaParola(PluginCall call) {
        try {
            seif().edit().putString(call.getString("email", ""), call.getString("parola", "")).apply();
            call.resolve();
        } catch (Exception e) {
            call.reject("Nu am putut salva parola: " + e.getMessage());
        }
    }

    @PluginMethod
    public void stergeParola(PluginCall call) {
        try {
            seif().edit().remove(call.getString("email", "")).apply();
            call.resolve();
        } catch (Exception e) {
            call.reject(e.getMessage());
        }
    }

    @PluginMethod
    public void testeaza(PluginCall call) {
        inFundal(call, () -> {
            String email = call.getString("email", "");
            Store s = conecteaza(email, call.getString("imapHost", ""), call.getInt("imapPort", 993));
            s.close();
            Transport t = sesiuneSmtp(call.getString("smtpHost", ""), call.getInt("smtpPort", 465)).getTransport("smtp");
            t.connect(call.getString("smtpHost", ""), call.getInt("smtpPort", 465), email, parola(email));
            t.close();
            return new JSObject();
        });
    }

    @PluginMethod
    public void citeste(PluginCall call) {
        inFundal(call, () -> {
            String email = call.getString("email", "");
            int n = call.getInt("n", 8);
            boolean necitite = Boolean.TRUE.equals(call.getBoolean("necitite", false));
            Store s = conecteaza(email, call.getString("imapHost", ""), call.getInt("imapPort", 993));
            Folder f = s.getFolder("INBOX");
            f.open(Folder.READ_ONLY);
            JSArray lista = new JSArray();
            int total = f.getMessageCount();
            int gasite = 0;
            for (int i = total; i >= 1 && gasite < n && i > total - 200; i--) {
                Message m = f.getMessage(i);
                if (necitite && m.isSet(Flags.Flag.SEEN)) continue;
                lista.put(descrie(m, ((UIDFolder) f).getUID(m), true));
                gasite++;
            }
            f.close(false);
            s.close();
            JSObject r = new JSObject();
            r.put("mesaje", lista);
            return r;
        });
    }

    @PluginMethod
    public void noi(PluginCall call) {
        inFundal(call, () -> {
            org.json.JSONObject cont = new org.json.JSONObject();
            cont.put("email", call.getString("email", ""));
            cont.put("ms", Boolean.TRUE.equals(call.getBoolean("ms", false)));
            cont.put("imapHost", call.getString("imapHost", ""));
            cont.put("imapPort", call.getInt("imapPort", 993));
            JSArray lista = new JSArray();
            for (String[] m : Posta.noi(getContext(), cont, call.getString("clientId", ""))) {
                JSObject o = new JSObject();
                o.put("nume", m[0]);
                o.put("subiect", m[1]);
                lista.put(o);
            }
            JSObject r = new JSObject();
            r.put("mesaje", lista);
            return r;
        });
    }

    /** Pornește / oprește verificarea mailurilor când aplicația e închisă. */
    @PluginMethod
    public void fundal(PluginCall call) {
        boolean activ = Boolean.TRUE.equals(call.getBoolean("activ", false));
        Context c = getContext();
        c.getSharedPreferences(Posta.STARE, Context.MODE_PRIVATE).edit()
                .putBoolean("activ", activ)
                .putString("conturi", call.getString("conturi", "[]"))
                .putString("clientId", call.getString("clientId", ""))
                .apply();
        androidx.work.WorkManager wm = androidx.work.WorkManager.getInstance(c);
        if (activ) {
            androidx.work.PeriodicWorkRequest cerere = new androidx.work.PeriodicWorkRequest.Builder(
                    MailWorker.class, 15, java.util.concurrent.TimeUnit.MINUTES)
                    .setConstraints(new androidx.work.Constraints.Builder()
                            .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                    .build();
            wm.enqueueUniquePeriodicWork("mailuri", androidx.work.ExistingPeriodicWorkPolicy.KEEP, cerere);
        } else {
            wm.cancelUniqueWork("mailuri");
        }
        call.resolve();
    }

    /** Token Microsoft proaspăt pentru Outlook / Hotmail / Microsoft 365. */
    @PluginMethod
    public void msToken(PluginCall call) {
        inFundal(call, () -> {
            JSObject r = new JSObject();
            r.put("token", Posta.msToken(getContext(), call.getString("email", ""), call.getString("clientId", "")));
            return r;
        });
    }

    @PluginMethod
    public void trimite(PluginCall call) {
        inFundal(call, () -> {
            String email = call.getString("email", "");
            String host = call.getString("smtpHost", "");
            int port = call.getInt("smtpPort", 465);
            Session ses = sesiuneSmtp(host, port);
            MimeMessage m = new MimeMessage(ses);
            String nume = call.getString("nume", "");
            m.setFrom(nume.isEmpty() ? new InternetAddress(email) : new InternetAddress(email, nume, "UTF-8"));
            m.setRecipients(Message.RecipientType.TO, InternetAddress.parse(call.getString("catre", "")));
            m.setSubject(call.getString("subiect", ""), "UTF-8");
            m.setText(call.getString("corp", ""), "UTF-8");
            m.setSentDate(new Date());
            String inReply = call.getString("inReplyTo", "");
            if (!inReply.isEmpty()) {
                m.setHeader("In-Reply-To", inReply);
                m.setHeader("References", (call.getString("references", "") + " " + inReply).trim());
            }
            m.saveChanges();
            Transport t = ses.getTransport("smtp");
            t.connect(host, port, email, parola(email));
            t.sendMessage(m, m.getAllRecipients());
            t.close();
            // copie în „Trimise” (Gmail o face singur)
            if (!host.contains("gmail")) {
                try {
                    Store s = conecteaza(email, call.getString("imapHost", ""), call.getInt("imapPort", 993));
                    for (String nf : new String[]{"Sent", "INBOX.Sent", "Sent Items", "Sent Messages", "Trimise"}) {
                        Folder f = s.getFolder(nf);
                        if (f.exists()) {
                            m.setFlag(Flags.Flag.SEEN, true);
                            f.appendMessages(new Message[]{m});
                            break;
                        }
                    }
                    s.close();
                } catch (Exception ignorat) {
                    // nu e grav dacă nu putem pune copia
                }
            }
            return new JSObject();
        });
    }
}
