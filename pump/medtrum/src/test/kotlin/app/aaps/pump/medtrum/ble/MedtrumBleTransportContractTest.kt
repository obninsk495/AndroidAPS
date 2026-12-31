package app.aaps.pump.medtrum.ble

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothProfile
import org.junit.Test
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.mockito.kotlin.verify
import org.robolectric.Shadows.shadowOf
import android.bluetooth.BluetoothAdapter
import android.content.Context
import app.aaps.core.interfaces.pump.ble.BleTransport
import app.aaps.shared.tests.ble.BleTransportContract
import org.mockito.kotlin.mock
import java.util.UUID

/**
 * The Medtrum radio code against the shared Bluetooth contract. Medtrum tells its link and data through its own
 * `MedtrumBleCallback` and finds its characteristics by itself after a connect, so only the shared part of the contract
 * runs here.
 */
class MedtrumBleTransportContractTest : BleTransportContract() {

    override val profile = GattProfile(
        service = UUID.fromString("669A9001-0008-968F-E311-6050405558B3"),
        notify = UUID.fromString("669a9120-0008-968f-e311-6050405558b3"),
        write = UUID.fromString("669a9101-0008-968f-e311-6050405558b3")
    )
    override val advertisedName = "MT"
    override val reportsThroughListener = false

    override fun createTransport(context: Context, adapter: BluetoothAdapter): BleTransport = MedtrumBleTransportImpl(mock(), context, mock(), mock())

    // The generic listener fixture cannot exercise Medtrum's dual CCCD handshake.
    private val callback = mock<MedtrumBleCallback>()

    @Suppress("DEPRECATION")
    private fun openRadio(): BluetoothGatt {
        (transport as MedtrumBleTransport).setMedtrumCallback(callback)
        assertTrue(transport.gatt.connect(ADDRESS))
        val radio = shadowOf(device).bluetoothGatts.last()
        val service = BluetoothGattService(profile.service, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        for ((uuid, properties) in listOf(
            profile.notify to BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            profile.write to (BluetoothGattCharacteristic.PROPERTY_INDICATE or BluetoothGattCharacteristic.PROPERTY_WRITE)
        )) {
            val c = BluetoothGattCharacteristic(uuid, properties, BluetoothGattCharacteristic.PERMISSION_WRITE or BluetoothGattCharacteristic.PERMISSION_READ)
            c.addDescriptor(BluetoothGattDescriptor(CCCD, BluetoothGattDescriptor.PERMISSION_WRITE or BluetoothGattDescriptor.PERMISSION_READ))
            service.addCharacteristic(c)
            shadowOf(radio).allowCharacteristicNotification(c)
        }
        shadowOf(radio).addDiscoverableService(service)
        shadowOf(radio).gattCallback.onConnectionStateChange(radio, BluetoothGatt.GATT_SUCCESS, BluetoothProfile.STATE_CONNECTED)
        await("Medtrum read and write pair") { transport.gatt.findCharacteristics() }
        return radio
    }

    @Test fun medtrumDiscoversBothCharacteristics() {
        assertFalse(transport.gatt.findCharacteristics())
        openRadio()
        assertTrue(transport.gatt.findCharacteristics())
    }

    @Suppress("DEPRECATION")
    @Test fun medtrumEnablesNotificationsAndIndications() {
        val service = openRadio().getService(profile.service)
        assertArrayEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE, service.getCharacteristic(profile.notify).getDescriptor(CCCD).value)
        assertArrayEquals(BluetoothGattDescriptor.ENABLE_INDICATION_VALUE, service.getCharacteristic(profile.write).getDescriptor(CCCD).value)
    }

    @Suppress("DEPRECATION")
    @Test fun medtrumReportsLinkAndTearsDownCharacteristics() {
        val radio = openRadio()
        val cb = shadowOf(radio).gattCallback
        val descriptor = radio.getService(profile.service).getCharacteristic(profile.write).getDescriptor(CCCD)
        cb.onDescriptorRead(radio, descriptor, BluetoothGatt.GATT_SUCCESS)
        verify(callback, org.mockito.kotlin.atLeastOnce()).onConnected()
        cb.onConnectionStateChange(radio, BluetoothGatt.GATT_SUCCESS, BluetoothProfile.STATE_DISCONNECTED)
        verify(callback).onDisconnected()
        assertFalse(transport.gatt.findCharacteristics())
    }

    @Suppress("DEPRECATION")
    @Test fun medtrumNotificationGoesToDriver() {
        val radio = openRadio()
        val c = radio.getService(profile.service).getCharacteristic(profile.notify)
        val data = byteArrayOf(5, 6)
        c.value = data
        shadowOf(radio).gattCallback.onCharacteristicChanged(radio, c)
        verify(callback).onNotification(data)
    }

    @Test fun medtrumWritesThroughDiscoveredCharacteristic() {
        val radio = openRadio()
        val data = byteArrayOf(2, 4)
        transport.gatt.writeCharacteristic(data)
        await("Medtrum write") { shadowOf(radio).latestWrittenBytes?.contentEquals(data) == true }
        assertArrayEquals(data, radio.getService(profile.service).getCharacteristic(profile.write).value)
    }

    @Suppress("DEPRECATION")
    @Test fun closedGattCannotInjectOldNotificationsIntoNewLink() {
        val old = openRadio()
        val c = old.getService(profile.service).getCharacteristic(profile.notify)
        val oldCallback = shadowOf(old).gattCallback
        transport.gatt.close()
        openRadio()
        val fresh = mock<MedtrumBleCallback>()
        (transport as MedtrumBleTransport).setMedtrumCallback(fresh)
        c.value = byteArrayOf(3, 5)
        oldCallback.onCharacteristicChanged(old, c)
        org.mockito.kotlin.verify(fresh, org.mockito.kotlin.never()).onNotification(org.mockito.kotlin.any())
    }
}
