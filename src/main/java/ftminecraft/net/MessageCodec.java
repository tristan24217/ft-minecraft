package ftminecraft.net;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

import ftminecraft.entity.PlayerSave;

/**
 * Traduction des messages dans les deux sens en octets.
 */
public final class MessageCodec {
    
    // Version du protocole envoyée avec le Hello
    public static final int PROTOCOL_VERSION = 2;

    // Types des messages : de 1 à 19 du client vers le serveur et à partir de 20 l'inverse.
    private static final int HELLO = 1, PLAYER_MOVE = 2, PLAYER_SNAPSHOT = 3, SET_BLOCK = 4, TIME_SPEED = 5, BYE = 6;
    private static final int WELCOME = 20, CHUNK_EDITS = 21, BLOCK_CHANGED = 22, TIME_SYNC = 23, DISCONNECT = 24;
    private static final int PLAYER_JOINED = 25, PLAYER_UPDATE = 26, PLAYER_LEFT = 27;

    private MessageCodec() {}

    /** Convertion du message */
    public static byte[] encode(Message message) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(64);
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            if (message instanceof Message.Hello m) {
                out.writeByte(HELLO);
                out.writeInt(PROTOCOL_VERSION);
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
            } else if (message instanceof Message.Bye) {
                out.writeByte(BYE);
            } else if (message instanceof Message.Welcome m) {
                out.writeByte(WELCOME);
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
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        int type = in.readUnsignedByte();
        Message message;
        switch (type) {
            case HELLO -> {
                int version = in.readInt();
                if (version != PROTOCOL_VERSION) {
                    throw new IOException("version du protocole " + version + ", attendue " + PROTOCOL_VERSION);
                }
                message = new Message.Hello(in.readUTF());
            }
            case PLAYER_MOVE -> message = new Message.PlayerMove(in.readDouble(), in.readDouble(), in.readDouble(),
                    in.readFloat(), in.readFloat());
            case PLAYER_SNAPSHOT -> message = new Message.PlayerSnapshot(readState(in), readBytes(in));
            case SET_BLOCK -> message = new Message.SetBlock(in.readInt(), in.readInt(), in.readInt(), in.readByte());
            case TIME_SPEED -> message = new Message.TimeSpeed(in.readBoolean());
            case BYE -> message = new Message.Bye();
            case WELCOME -> {
                long seed = in.readLong();
                double time = in.readDouble();
                PlayerSave.State saved = in.readBoolean() ? readState(in) : null;
                message = new Message.Welcome(seed, time, saved, readBytes(in));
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
