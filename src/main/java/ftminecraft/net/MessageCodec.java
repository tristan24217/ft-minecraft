package ftminecraft.net;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.EOFException;

import ftminecraft.entity.PlayerSave;

/**
 * Traduction des messages dans les deux sens en octets.
 */
public final class MessageCodec {
    
    // Version du protocole envoyée avec le Hello
    public static final int PROTOCOL_VERSION = 10;

    // Types des messages : de 1 à 19 du client vers le serveur et à partir de 20 l'inverse.
    private static final int HELLO = 1, PLAYER_MOVE = 2, PLAYER_SNAPSHOT = 3, SET_BLOCK = 4, TIME_SPEED = 5, BYE = 6, TOSS_ITEM = 7, CHAT_SEND = 8, ATTACK_MOB = 9, RESPAWN = 10, SWING = 11;
    private static final int WELCOME = 20, CHUNK_EDITS = 21, BLOCK_CHANGED = 22, TIME_SYNC = 23, DISCONNECT = 24;
    private static final int PLAYER_JOINED = 25, PLAYER_UPDATE = 26, PLAYER_LEFT = 27;
    private static final int ITEM_SPAWNED = 28, ITEM_MOVED = 29, ITEM_REMOVED = 30, ITEM_COLLECTED = 31, CHAT = 32;
    private static final int MOB_SPAWNED = 33, MOB_MOVED = 34, MOB_REMOVED = 35, PLAYER_HEALTH = 36, ENTITY_EVENT = 37;
    private static final int ITEM_COUNT = 38;

    private MessageCodec() {}

    /** Convertion du message */
    public static byte[] encode(Message message) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(64);
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            if (message instanceof Message.Hello m) {
                out.writeByte(HELLO);
                out.writeInt(m.version());
                out.writeUTF(m.name());
            } else if (message instanceof Message.PlayerMove m) {
                out.writeByte(PLAYER_MOVE);
                out.writeDouble(m.x());
                out.writeDouble(m.y());
                out.writeDouble(m.z());
                out.writeFloat(m.yaw());
                out.writeFloat(m.pitch());
            } else if (message instanceof Message.PlayerSnapshot m) {
                out.writeByte(PLAYER_SNAPSHOT);
                writeState(out, m.state());
                writeBytes(out, m.inventory());
            } else if (message instanceof Message.SetBlock m) {
                out.writeByte(SET_BLOCK);
                out.writeInt(m.x());
                out.writeInt(m.y());
                out.writeInt(m.z());
                out.writeByte(m.block());
            } else if (message instanceof Message.TimeSpeed m) {
                out.writeByte(TIME_SPEED);
                out.writeBoolean(m.fast());
            } else if (message instanceof Message.TossItem m) {
                out.writeByte(TOSS_ITEM);
                out.writeByte(m.block());
                out.writeInt(m.count());
                out.writeDouble(m.x());
                out.writeDouble(m.y());
                out.writeDouble(m.z());
                out.writeFloat(m.dx());
                out.writeFloat(m.dy());
                out.writeFloat(m.dz());
            } else if (message instanceof Message.MobSpawned m) {
                out.writeByte(MOB_SPAWNED);
                out.writeInt(m.id());
                out.writeByte(m.type());
                out.writeDouble(m.x());
                out.writeDouble(m.y());
                out.writeDouble(m.z());
                out.writeFloat(m.yaw());
                out.writeFloat(m.pitch());
            } else if (message instanceof Message.MobMoved m) {
                out.writeByte(MOB_MOVED);
                out.writeInt(m.id());
                out.writeDouble(m.x());
                out.writeDouble(m.y());
                out.writeDouble(m.z());
                out.writeFloat(m.yaw());
                out.writeFloat(m.pitch());
            } else if (message instanceof Message.MobRemoved m) {
                out.writeByte(MOB_REMOVED);
                out.writeInt(m.id());
            } else if (message instanceof Message.AttackMob m) {
                out.writeByte(ATTACK_MOB);
                out.writeInt(m.id());
            } else if (message instanceof Message.Respawn) {
                out.writeByte(RESPAWN);
             } else if (message instanceof Message.Swing) {
                out.writeByte(SWING);
            } else if (message instanceof Message.ChatSend m) {
                out.writeByte(CHAT_SEND);
                out.writeUTF(m.text());
            } else if (message instanceof Message.Bye) {
                out.writeByte(BYE);
            } else if (message instanceof Message.Welcome m) {
                out.writeByte(WELCOME);
                out.writeInt(m.playerId());
                out.writeLong(m.seed());
                out.writeDouble(m.time());
                out.writeBoolean(m.saved() != null);
                if (m.saved() != null) {
                    writeState(out, m.saved());
                }
                writeBytes(out, m.inventory());
            } else if (message instanceof Message.ChunkEdits m) {
                out.writeByte(CHUNK_EDITS);
                out.writeInt(m.cx());
                out.writeInt(m.cz());
                out.writeInt(m.indices().length);
                for (int i = 0; i < m.indices().length; i++) {
                    out.writeShort(m.indices()[i]);
                    out.writeByte(m.blocks()[i]);
                }
            } else if (message instanceof Message.BlockChanged m) {
                out.writeByte(BLOCK_CHANGED);
                out.writeInt(m.x());
                out.writeInt(m.y());
                out.writeInt(m.z());
                out.writeByte(m.block());
            } else if (message instanceof Message.TimeSync m) {
                out.writeByte(TIME_SYNC);
                out.writeDouble(m.time());
                out.writeDouble(m.speed());
            } else if (message instanceof Message.Disconnect m) {
                out.writeByte(DISCONNECT);
                out.writeUTF(m.reason());
                        } else if (message instanceof Message.PlayerJoined m) {
                out.writeByte(PLAYER_JOINED);
                out.writeInt(m.id());
                out.writeUTF(m.name());
                out.writeDouble(m.x());
                out.writeDouble(m.y());
                out.writeDouble(m.z());
                out.writeFloat(m.yaw());
                out.writeFloat(m.pitch());
            } else if (message instanceof Message.PlayerUpdate m) {
                out.writeByte(PLAYER_UPDATE);
                out.writeInt(m.id());
                out.writeDouble(m.x());
                out.writeDouble(m.y());
                out.writeDouble(m.z());
                out.writeFloat(m.yaw());
                out.writeFloat(m.pitch());
            } else if (message instanceof Message.PlayerLeft m) {
                out.writeByte(PLAYER_LEFT);
                out.writeInt(m.id());
            } else if (message instanceof Message.ItemSpawned m) {
                out.writeByte(ITEM_SPAWNED);
                out.writeInt(m.id());
                out.writeByte(m.block());
                out.writeInt(m.count());
                out.writeDouble(m.x());
                out.writeDouble(m.y());
                out.writeDouble(m.z());
            } else if (message instanceof Message.ItemMoved m) {
                out.writeByte(ITEM_MOVED);
                out.writeInt(m.id());
                out.writeDouble(m.x());
                out.writeDouble(m.y());
                out.writeDouble(m.z());
            } else if (message instanceof Message.ItemRemoved m) {
                out.writeByte(ITEM_REMOVED);
                out.writeInt(m.id());
            } else if (message instanceof Message.ItemCount m) {
                out.writeByte(ITEM_COUNT);
                out.writeInt(m.id());
                out.writeInt(m.count());
            } else if (message instanceof Message.ItemCollected m) {
                out.writeByte(ITEM_COLLECTED);
                out.writeInt(m.id());
                out.writeInt(m.playerId());
                out.writeByte(m.block());
                out.writeInt(m.count());
            } else if (message instanceof Message.PlayerHealth m) {
                out.writeByte(PLAYER_HEALTH);
                out.writeInt(m.health());
                out.writeFloat(m.knockX());
                out.writeFloat(m.knockY());
                out.writeFloat(m.knockZ());
            } else if (message instanceof Message.EntityEvent m) {
                out.writeByte(ENTITY_EVENT);
                out.writeInt(m.id());
                out.writeBoolean(m.mob());
                out.writeByte(m.event());
            } else if (message instanceof Message.Chat m) {
                out.writeByte(CHAT);
                out.writeUTF(m.from());
                out.writeUTF(m.text());
            } else {
                throw new IllegalArgumentException("Message inconnu : " + message);
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return bytes.toByteArray();
    }

    /** Lecture d'un message. */
    public static Message decode(byte[] data) throws IOException {
        try {
            return decodeFields(data);
        } catch (EOFException e) {
            int type = data.length > 0 ? data[0] & 0xFF : -1;
            throw new IOException("message de type " + type + " trop court (" + data.length + " octets)");
        }
    }

    public static Message decodeFields(byte[] data) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        int type = in.readUnsignedByte();
        Message message;
        switch (type) {
            case HELLO ->  message = new Message.Hello(in.readInt(), in.readUTF());
            case PLAYER_MOVE -> message = new Message.PlayerMove(in.readDouble(), in.readDouble(), in.readDouble(),
                    in.readFloat(), in.readFloat());
            case PLAYER_SNAPSHOT -> message = new Message.PlayerSnapshot(readState(in), readBytes(in));
            case SET_BLOCK -> message = new Message.SetBlock(in.readInt(), in.readInt(), in.readInt(), in.readByte());
            case TIME_SPEED -> message = new Message.TimeSpeed(in.readBoolean());
            case TOSS_ITEM -> message = new Message.TossItem(in.readByte(), in.readInt(), in.readDouble(), in.readDouble(),
                    in.readDouble(), in.readFloat(), in.readFloat(), in.readFloat());
            case ATTACK_MOB -> message = new Message.AttackMob(in.readInt());
            case RESPAWN -> message = new Message.Respawn();
            case SWING -> message = new Message.Swing();
            case CHAT_SEND -> message = new Message.ChatSend(in.readUTF());
            case BYE -> message = new Message.Bye();
            case WELCOME -> {
                int playerId = in.readInt();
                long seed = in.readLong();
                double time = in.readDouble();
                PlayerSave.State saved = in.readBoolean() ? readState(in) : null;
                message = new Message.Welcome(playerId, seed, time, saved, readBytes(in));
            }
            case CHUNK_EDITS -> {
                int cx = in.readInt();
                int cz = in.readInt();
                int count = in.readInt();
                if (count < 0 || count > 65536) {
                    throw new IOException("nombre de modifications invalide : " + count);
                }
                int[] indices = new int[count];
                byte[] blocks = new byte[count];
                for (int i = 0; i < count; i++) {
                    indices[i] = in.readUnsignedShort();
                    blocks[i] = in.readByte();
                }
                message = new Message.ChunkEdits(cx, cz, indices, blocks);
            }
            case BLOCK_CHANGED -> message = new Message.BlockChanged(in.readInt(), in.readInt(), in.readInt(), in.readByte());
            case TIME_SYNC -> message = new Message.TimeSync(in.readDouble(), in.readDouble());
            case DISCONNECT -> message = new Message.Disconnect(in.readUTF());
            case PLAYER_JOINED -> message = new Message.PlayerJoined(in.readInt(), in.readUTF(), in.readDouble(),
                    in.readDouble(), in.readDouble(), in.readFloat(), in.readFloat());
            case PLAYER_UPDATE -> message = new Message.PlayerUpdate(in.readInt(), in.readDouble(), in.readDouble(),
                    in.readDouble(), in.readFloat(), in.readFloat());
            case PLAYER_LEFT -> message = new Message.PlayerLeft(in.readInt());
            case ITEM_SPAWNED -> message = new Message.ItemSpawned(in.readInt(), in.readByte(), in.readInt(), in.readDouble(),
                    in.readDouble(), in.readDouble());
            case ITEM_MOVED -> message = new Message.ItemMoved(in.readInt(), in.readDouble(), in.readDouble(),
                    in.readDouble());
            case ITEM_REMOVED -> message = new Message.ItemRemoved(in.readInt());
            case ITEM_COUNT -> message = new Message.ItemCount(in.readInt(), in.readInt());
            case ITEM_COLLECTED -> message = new Message.ItemCollected(in.readInt(), in.readInt(), in.readByte(),
                    in.readInt());
            case CHAT -> message = new Message.Chat(in.readUTF(), in.readUTF());
            case MOB_SPAWNED -> message = new Message.MobSpawned(in.readInt(), in.readByte(), in.readDouble(),
                    in.readDouble(), in.readDouble(), in.readFloat(), in.readFloat());
            case MOB_MOVED -> message = new Message.MobMoved(in.readInt(), in.readDouble(), in.readDouble(),
                    in.readDouble(), in.readFloat(), in.readFloat());
            case MOB_REMOVED -> message = new Message.MobRemoved(in.readInt());
            case PLAYER_HEALTH -> message = new Message.PlayerHealth(in.readInt(), in.readFloat(), in.readFloat(),
                    in.readFloat());
            case ENTITY_EVENT -> message = new Message.EntityEvent(in.readInt(), in.readBoolean(), in.readByte());
            default -> throw new IOException("type de message inconnu : " + type);
        }
        if (in.available() > 0) {
            throw new IOException("octets en trop dans le message " + type);
        }
        return message;
    }

    private static void writeState(DataOutputStream out, PlayerSave.State state) throws IOException {
        out.writeDouble(state.x());
        out.writeDouble(state.y());
        out.writeDouble(state.z());
        out.writeFloat(state.yaw());
        out.writeFloat(state.pitch());
        out.writeBoolean(state.flying());
        out.writeBoolean(state.noclip());
    }

    private static PlayerSave.State readState(DataInputStream in) throws IOException {
        return new PlayerSave.State(in.readDouble(), in.readDouble(), in.readDouble(), in.readFloat(), in.readFloat(),
                in.readBoolean(), in.readBoolean());
    }

    private static void writeBytes(DataOutputStream out, byte[] bytes) throws IOException {
        byte[] safe = bytes == null ? new byte[0] : bytes;
        out.writeInt(safe.length);
        out.write(safe);
    }

    private static byte[] readBytes(DataInputStream in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > 1 << 16) {
            throw new IOException("longueur invalide : " + length);
        }
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        return bytes;
    }
}
