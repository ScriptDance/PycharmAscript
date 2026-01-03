package com.aojoy.ascript.devices;

import com.aojoy.ascript.http.Result;

import java.util.HashMap;
import java.util.Map;

public class DeviceManager {
    private static DeviceManager deviceManager;

    private HashMap<String,AsDevice> devices = new HashMap<>();


    public boolean addDevice(AsDevice device){
        devices.put(device.getId(),device);
        return true;
    }

    public boolean removeDevice(AsDevice device){
        devices.remove(device.getId());
        return true;
    }

    public boolean updateDevice(AsDevice device){
        devices.put(device.getId(),device);
        return true;
    }

    public AsDevice queryDevice(String id){
        return devices.get(id);
    }

    public Map<String,AsDevice> queryAllDevice(){
        return devices;
    }
}
