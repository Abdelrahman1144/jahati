package com.jahati.phone;

import android.content.BroadcastReceiver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

/** Stores incoming texts while جهاتي is the default SMS app. */
public class SmsReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context c, Intent i) {
        try {
            if (i == null || !Telephony.Sms.Intents.SMS_DELIVER_ACTION.equals(i.getAction())) return;
            SmsMessage[] parts = Telephony.Sms.Intents.getMessagesFromIntent(i);
            if (parts == null) return;
            StringBuilder body = new StringBuilder();
            String from = null;
            long when = System.currentTimeMillis();
            for (SmsMessage m : parts) {
                if (m == null) continue;
                if (from == null) from = m.getOriginatingAddress();
                if (m.getTimestampMillis() > 0) when = m.getTimestampMillis();
                if (m.getMessageBody() != null) body.append(m.getMessageBody());
            }
            if (from == null || body.length() == 0) return;
            ContentValues v = new ContentValues();
            v.put(Telephony.Sms.ADDRESS, from);
            v.put(Telephony.Sms.BODY, body.toString());
            v.put(Telephony.Sms.DATE, when);
            v.put(Telephony.Sms.DATE_SENT, when);
            v.put(Telephony.Sms.READ, 0);
            v.put(Telephony.Sms.SEEN, 0);
            v.put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX);
            c.getContentResolver().insert(Telephony.Sms.Inbox.CONTENT_URI, v);
        } catch (Throwable ignored) {
        }
    }
}
