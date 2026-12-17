package es.rbalaguer.dataplug;

import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Activador: el móvil se conecta (o desconecta) del Bluetooth del coche. */
public class BtReceiver extends BroadcastReceiver {
    @Override
    @SuppressWarnings("deprecation")
    public void onReceive(Context c, Intent i) {
        BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
        String car = Config.carAddr(c);
        if (d == null || car == null || !car.equalsIgnoreCase(d.getAddress())) return;
        if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(i.getAction())) {
            CarService.log(c, "Bluetooth del coche conectado: arrancando.");
            CarService.start(c, CarService.ACTION_CAR_ON);
        } else if (BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(i.getAction())) {
            CarService.log(c, "Bluetooth del coche desconectado.");
            CarService s = CarService.instance;
            if (s != null) s.carOff();
        }
    }
}
