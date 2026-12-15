package com.oddmarket;

import android.app.Notification;
import android.app.Service;
import android.content.pm.ServiceInfo;

final class Api29 {

    private Api29() {
    }

    static void startForegroundDataSync(Service service, int id, Notification notification) {
        service.startForeground(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
    }
}
