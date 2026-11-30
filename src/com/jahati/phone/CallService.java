package com.jahati.phone;

import android.telecom.Call;
import android.telecom.InCallService;

public class CallService extends InCallService {

    @Override
    public void onCreate() {
        T.bind(this);
        super.onCreate();
        CallManager.init(this);
        CallManager.setService(this);
        CallNotifier.ensureChannels(this);
    }

    @Override
    public void onCallAdded(Call call) {
        super.onCallAdded(call);
        CallManager.onCallAdded(this, call);
    }

    @Override
    public void onCallRemoved(Call call) {
        super.onCallRemoved(call);
        CallManager.onCallRemoved(this, call);
    }

    @Override
    public void onDestroy() {
        CallOverlay.hide(this);
        CallManager.setService(null);
        super.onDestroy();
    }
}
