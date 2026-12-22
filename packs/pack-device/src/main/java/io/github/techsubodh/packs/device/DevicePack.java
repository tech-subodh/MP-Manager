package io.github.techsubodh.packs.device;

import io.github.techsubodh.plugins.api.ToolPack;
import io.github.techsubodh.plugins.api.ToolPlugin;

import java.util.Arrays;
import java.util.List;

/**
 * Downloadable device & hardware tools pack.
 */
public class DevicePack implements ToolPack {

    @Override
    public String packId() {
        return "device";
    }

    @Override
    public int version() {
        return 2;
    }

    @Override
    public List<ToolPlugin> tools() {
        return Arrays.<ToolPlugin>asList(
                new DeviceHubTool(),
                new ClockTool(),
                new MeasureTool(),
                new MagnifierTool(),
                new VolumeTool(),
                new VibrationTool(),
                new LevelTool(),
                new CompassTool(),
                new RingtoneTool(),
                new WallpaperTool());
    }
}
