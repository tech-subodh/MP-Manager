/*
 * Privilege layer — service provider interface.
 */
package io.github.techsubodh.privilege.spi;

import io.github.techsubodh.privilege.api.InstallerSession;
import android.content.Context;

/** Backend can silently install packages. */
public interface InstallerCap extends Capability {
    InstallerSession openInstaller(Context context);
}
