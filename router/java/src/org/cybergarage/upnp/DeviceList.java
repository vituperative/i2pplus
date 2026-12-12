/*
 * CyberUPnP for Java
 * Copyright (C) Satoshi Konno 2002
 */

package org.cybergarage.upnp;

import java.util.Vector;

/**
 * <p>A collection of UPnP devices.
 *
 * <p>This class extends Vector to manage multiple Device objects that represent UPnP devices
 * discovered on the network. It provides type-safe collection management for device enumeration and
 * organization.
 *
 * <p>Key features:
 *
 * <ul>
 *   <li>Type-safe device collection
 *   <li>XML element name constant
 *   <li>Vector-based implementation for efficiency
 *   <li>Device discovery result management
 *   <li>Control point integration
 * </ul>
 *
 * <p>This class is used by UPnP control points to maintain collections of discovered devices,
 * enabling organized device management and enumeration for application use.
 *
 * @since 1.0
 */
public class DeviceList extends Vector<Device> {

    /** <p>XML element name of a device list in a device description. */
    public static final String ELEM_NAME = "deviceList";

    /** <p>Creates an empty device list. */
    public DeviceList() {}

    /**
     * <p>Returns the device stored at the specified position.
     *
     * @param n the zero-based index of the wanted device
     * @return the device at that index, or null if the index is out of range
     */
    public Device getDevice(int n) {
        return get(n);
    }
}
