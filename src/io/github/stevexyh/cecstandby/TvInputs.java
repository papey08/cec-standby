package io.github.stevexyh.cecstandby;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Current TV input for firmware that leaves Settings.System tv_input_id unset (TCL): the input of
 * TvInputManagerService's main session, as printed by {@code dumpsys tv_input}.
 *
 * <p>When a CEC source switches the TV over (One Touch Play), TCL tunes the per-device input that
 * the framework creates for the CEC device (for example {@code .../HDMI100004}) rather than the
 * port's hardware input. {@link #currentInput} reports such a session as the hardware input of
 * the device's HDMI port, so a profile only names the hardware input.
 */
final class TvInputs {
    private static final Pattern MAIN = Pattern.compile("(?m)^\\s*mainSessionToken: (\\S+)\\s*$");
    private static final Pattern CEC_DEVICE = Pattern.compile("(?m)^\\s*CEC: logical_address: 0x([0-9a-fA-F]{2}) .*\\bport_id: (\\d+)\\s*$");
    private static final Pattern HARDWARE = Pattern.compile("TvInputHardwareInfo \\{id=(\\d+),[^}]*\\bhdmi_port=(\\d+)\\b");
    private TvInputs() { }

    /** Returns the main session's input id, or "null" (like an unset setting) when there is none. */
    static String mainSessionInput(String dump) {
        Matcher main = MAIN.matcher(dump);
        if (!main.find() || "null".equals(main.group(1))) return "null";
        Matcher session = Pattern.compile("(?m)^\\s*" + Pattern.quote(main.group(1)) +
                ": \\S*SessionState@\\S+\\s*\\n\\s*inputId: (\\S+)\\s*$").matcher(dump);
        return session.find() ? session.group(1) : "null";
    }

    /** The main session's input, with a CEC device input replaced by its port's hardware input. */
    static String currentInput(String dump) {
        String input = mainSessionInput(dump);
        String port = cecDevicePort(dump, input);
        if (port == null) return input;
        String hardware = hardwareInput(dump, port);
        return hardware == null ? input : hardware;
    }

    private static String cecDevicePort(String dump, String input) {
        if ("null".equals(input)) return null;
        String deviceId = null;
        Matcher map = Pattern.compile("(?m)^\\s*(\\d+): " + Pattern.quote(input) + "\\s*$").matcher(section(dump, "mHdmiInputIdMap:"));
        if (map.find()) deviceId = map.group(1);
        if (deviceId == null) return null;
        // HdmiDeviceInfo.idForCecDevice(): a CEC device's id is its logical address.
        Matcher device = CEC_DEVICE.matcher(section(dump, "mHdmiDeviceList:"));
        while (device.find()) if (Integer.parseInt(device.group(1), 16) == Integer.parseInt(deviceId)) return device.group(2);
        return null;
    }

    private static String hardwareInput(String dump, String port) {
        Matcher hardware = HARDWARE.matcher(dump);
        while (hardware.find()) {
            if (!port.equals(hardware.group(2))) continue;
            Matcher input = Pattern.compile("(?m)^\\s*" + hardware.group(1) + ": (\\S+/\\S+)\\s*$").matcher(section(dump, "mHardwareInputIdMap:"));
            if (input.find()) return input.group(1);
        }
        return null;
    }

    /** Lines below {@code header} that are indented deeper than it. */
    private static String section(String dump, String header) {
        StringBuilder out = new StringBuilder();
        int indent = -1;
        for (String line : dump.split("\n")) {
            int depth = line.length() - line.replaceFirst("^\\s+", "").length();
            if (indent < 0) { if (line.trim().startsWith(header)) indent = depth; continue; }
            if (line.trim().isEmpty()) continue;
            if (depth <= indent) break;
            out.append(line).append('\n');
        }
        return out.toString();
    }
}
