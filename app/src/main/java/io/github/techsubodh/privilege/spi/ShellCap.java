/*
 * Privilege layer — service provider interface.
 */
package io.github.techsubodh.privilege.spi;

import io.github.techsubodh.privilege.api.ShellSession;

/** Backend can execute shell commands. */
public interface ShellCap extends Capability {
    ShellSession openShell();
}
