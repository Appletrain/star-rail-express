// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.mod_whitelist.server.network;
import net.exmo.sre.mod_whitelist.common.utils.MWLogger;
import net.minecraft.server.level.ServerPlayer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
public class PlayerNetworkInfoUtil {
	private static final Map<String, String> MAC_CACHE = new ConcurrentHashMap<>();
	public static String getPlayerIP(ServerPlayer player) {
		try {
			InetSocketAddress socketAddress = (InetSocketAddress) player.connection.getRemoteAddress();
			InetAddress inetAddress = socketAddress.getAddress();
			return inetAddress != null ? inetAddress.getHostAddress() : "unknown";
		} catch (Exception e) {
			MWLogger.LOGGER.debug("Failed to get player IP address", e);
			return "unknown";
		}
	}
	public static String getPlayerMACAddress(ServerPlayer player) {
		try {
			InetSocketAddress socketAddress = (InetSocketAddress) player.connection.getRemoteAddress();
			InetAddress inetAddress = socketAddress.getAddress();
			if (inetAddress == null) { return "unknown"; }
			String ip = inetAddress.getHostAddress();
			if (ip == null || ip.isEmpty()) { return "unknown"; }
			String cached = MAC_CACHE.get(ip);
			if (cached != null) { return cached; }
			NetworkInterface networkInterface = NetworkInterface.getByInetAddress(inetAddress);
			if (networkInterface != null) {
				byte[] macBytes = networkInterface.getHardwareAddress();
				if (macBytes != null && macBytes.length > 0) {
					String mac = bytesToMACAddress(macBytes);
					MAC_CACHE.put(ip, mac);
					return mac;
				}
			}
			String mac = tryFindMACAddress();
			MAC_CACHE.put(ip, mac);
			return mac;
		} catch (Exception e) {
			MWLogger.LOGGER.debug("Failed to get player MAC address", e);
			return "unknown";
		}
	}
	private static String tryFindMACAddress() {
		try {
			Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
			while (interfaces.hasMoreElements()) {
				NetworkInterface networkInterface = interfaces.nextElement();
				if (networkInterface.isLoopback() || networkInterface.isVirtual()) { continue; }
				byte[] macBytes = networkInterface.getHardwareAddress();
				if (macBytes != null && macBytes.length > 0) { return bytesToMACAddress(macBytes); }
			}
		} catch (Exception e) { MWLogger.LOGGER.debug("Failed to find MAC address from network interfaces", e); }
		return "unknown";
	}
	private static String bytesToMACAddress(byte[] macBytes) {
		StringBuilder macAddress = new StringBuilder();
		for (int i = 0; i < macBytes.length; i++) {
			macAddress.append(String.format("%02X", macBytes[i]));
			if (i < macBytes.length - 1) { macAddress.append(":"); }
		}
		return macAddress.toString();
	}
	public static Map<String, String> getPlayerNetworkInfo(ServerPlayer player) {
		Map<String, String> info = new HashMap<>();
		info.put("ip", getPlayerIP(player));
		info.put("mac", getPlayerMACAddress(player));
		return info;
	}
}
