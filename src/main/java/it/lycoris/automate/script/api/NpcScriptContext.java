package it.lycoris.automate.script.api;

import it.lycoris.automate.npc.Npc;
import net.minecraft.core.BlockPos;

public class NpcScriptContext {
    private final Npc npc;

    public NpcScriptContext(Npc npc) {
        this.npc = npc;
    }

    public String getId() {
        return npc.data().id();
    }

    public String getName() {
        return npc.data().name();
    }

    public double getX() {
        return npc.getX();
    }

    public double getY() {
        return npc.getY();
    }

    public double getZ() {
        return npc.getZ();
    }

    public float getHealth() {
        return npc.getHealth();
    }

    public boolean isCreative() {
        return npc.isCreative();
    }

    public void setCreative(boolean creative) {
        npc.setCreative(creative);
    }

    public void chat(String message) {
        npc.chat(message);
    }

    public void jump() {
        npc.setInputs(false, false, false, false, true, false, false);
    }

    public void setInputs(boolean forward, boolean backward, boolean left, boolean right, boolean jump, boolean sneak, boolean sprint) {
        npc.setInputs(forward, backward, left, right, jump, sneak, sprint);
    }

    public void lookAt(double x, double y, double z) {
        npc.lookAt(x, y, z);
    }

    public void startMining(int x, int y, int z) {
        npc.startMining(new BlockPos(x, y, z));
    }

    public void stopMining() {
        npc.stopMining();
    }

    public void setSelectedSlot(int slot) {
        npc.setSelectedSlot(slot);
    }

    public void swingHand() {
        npc.leftClick();
    }
}
