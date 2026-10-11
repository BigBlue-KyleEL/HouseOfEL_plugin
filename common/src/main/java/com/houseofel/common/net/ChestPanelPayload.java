package com.houseofel.common.net;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/**
 * A small House of EL panel drawn beside an open chest window (schema 4): a job's material
 * checklist, one row per part — [checkbox] [item icon] in chest / needed (Kyle, 2026-10-11).
 * Sent when the chest opens and again as it changes; {@code open == false} takes it away.
 *
 * @param rows itemId is a namespaced item ("minecraft:sandstone") for the icon; label is the
 *             part's name, shown as a tooltip
 */
public record ChestPanelPayload(boolean open, String title, List<Row> rows) {

    public record Row(String itemId, String label, int have, int need) {
        public boolean done() { return have >= need; }
    }

    public ChestPanelPayload {
        rows = List.copyOf(rows);
    }

    public static ChestPanelPayload close() {
        return new ChestPanelPayload(false, "", List.of());
    }

    public byte[] toBytes() {
        try {
            var baos = new ByteArrayOutputStream();
            var dos = new DataOutputStream(baos);
            dos.writeBoolean(open);
            dos.writeUTF(title);
            dos.writeInt(rows.size());
            for (Row row : rows) {
                dos.writeUTF(row.itemId());
                dos.writeUTF(row.label());
                dos.writeInt(row.have());
                dos.writeInt(row.need());
            }
            return baos.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static ChestPanelPayload fromBytes(byte[] data) {
        try {
            var dis = new DataInputStream(new ByteArrayInputStream(data));
            boolean open = dis.readBoolean();
            String title = dis.readUTF();
            int count = dis.readInt();
            List<Row> rows = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                rows.add(new Row(dis.readUTF(), dis.readUTF(), dis.readInt(), dis.readInt()));
            }
            return new ChestPanelPayload(open, title, rows);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
