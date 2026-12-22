package io.github.techsubodh.packs.network;

import io.github.techsubodh.plugins.api.ToolPack;
import io.github.techsubodh.plugins.api.ToolPlugin;

import java.util.Collections;
import java.util.List;

/**
 * Downloadable network tools pack.
 */
public class NetworkPack implements ToolPack {

    @Override
    public String packId() {
        return "network";
    }

    @Override
    public int version() {
        return 2;
    }

    @Override
    public List<ToolPlugin> tools() {
        return Collections.<ToolPlugin>singletonList(new NetworkSuiteTool());
    }
}
