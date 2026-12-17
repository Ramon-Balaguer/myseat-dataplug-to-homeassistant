package es.rbalaguer.dataplug;

import android.companion.AssociationInfo;
import android.companion.CompanionDeviceService;

/**
 * El sistema avisa cuando el Bluetooth del coche asociado (Companion Device Manager)
 * aparece o desaparece. Complementa a BtReceiver.
 */
public class CarPresenceService extends CompanionDeviceService {
    @Override
    @SuppressWarnings("deprecation")
    public void onDeviceAppeared(String address) {
        CarService.log(this, "El sistema avisa: coche presente.");
        CarService.start(this, CarService.ACTION_CAR_ON);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onDeviceDisappeared(String address) {
        CarService s = CarService.instance;
        if (s != null) s.carOff();
    }

    @Override
    public void onDeviceAppeared(AssociationInfo info) {
        CarService.log(this, "El sistema avisa: coche presente.");
        CarService.start(this, CarService.ACTION_CAR_ON);
    }

    @Override
    public void onDeviceDisappeared(AssociationInfo info) {
        CarService s = CarService.instance;
        if (s != null) s.carOff();
    }
}
