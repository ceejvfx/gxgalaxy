package com.cjd.gxgalaxy;

import java.io.IOException;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * A compact animated-GIF (GIF89a) encoder in pure Java —
 * written for the GIF maker (v0.4) so no imaging library
 * joins the APK. Frames are raw ARGB pixel arrays; each is
 * quantized onto a fixed 256-colour 3-3-2 cube palette and
 * LZW-compressed. The fixed palette keeps the encoder small
 * and deterministic; at GIF sizes (480 px wide, ~10 fps)
 * the banding is part of the format's charm.
 *
 * Structure written: header, logical screen descriptor
 * with a global colour table, a NETSCAPE2.0 looping
 * extension (loops forever), then per frame a graphics
 * control extension (delay) + image descriptor + LZW data
 * in sub-blocks, and the trailer byte at finish().
 *
 * Desktop-tested structurally on synthetic frames (header,
 * dimensions, frame count, delays, loop block, trailer)
 * by walking the block stream.
 */
public final class GifEncoder {

    private final OutputStream out;
    private final int width;
    private final int height;
    private boolean finished;
    private int frames;

    public GifEncoder(OutputStream out, int width, int height)
            throws IOException {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("bad size");
        }
        this.out = out;
        this.width = width;
        this.height = height;
        writeHeader();
    }

    public int frameCount() {
        return frames;
    }

    private void writeHeader() throws IOException {
        out.write(new byte[]{'G', 'I', 'F', '8', '9', 'a'});
        writeShort(width);
        writeShort(height);
        // Global colour table present, 8-bit colour
        // resolution, 256 entries; background 0, square pixels.
        out.write(0xF7);
        out.write(0);
        out.write(0);
        for (int i = 0; i < 256; i++) {
            out.write(paletteRed(i));
            out.write(paletteGreen(i));
            out.write(paletteBlue(i));
        }
        // NETSCAPE2.0: loop forever.
        out.write(0x21);
        out.write(0xFF);
        out.write(11);
        out.write(new byte[]{'N', 'E', 'T', 'S', 'C', 'A', 'P', 'E',
                '2', '.', '0'});
        out.write(3);
        out.write(1);
        writeShort(0); // loop count 0 = forever
        out.write(0);
    }

    public static int paletteRed(int i) {
        return ((i >> 5) & 7) * 255 / 7;
    }

    public static int paletteGreen(int i) {
        return ((i >> 2) & 7) * 255 / 7;
    }

    public static int paletteBlue(int i) {
        return (i & 3) * 255 / 3;
    }

    /** Quantize one ARGB pixel to its palette index. */
    public static int indexOf(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return ((r >> 5) << 5) | ((g >> 5) << 2) | (b >> 6);
    }

    /**
     * Add one frame. argb must hold width*height pixels.
     * delayMs is rounded to the GIF's hundredths grid.
     */
    public void addFrame(int[] argb, int delayMs) throws IOException {
        if (finished) throw new IOException("encoder finished");
        if (argb == null || argb.length < width * height) {
            throw new IllegalArgumentException("frame too small");
        }
        byte[] indices = new byte[width * height];
        for (int i = 0; i < indices.length; i++) {
            indices[i] = (byte) indexOf(argb[i]);
        }
        // Graphics control extension: delay, no transparency.
        out.write(0x21);
        out.write(0xF9);
        out.write(4);
        out.write(0);
        writeShort(Math.max(2, delayMs / 10));
        out.write(0);
        out.write(0);
        // Image descriptor at origin, full size, no local table.
        out.write(0x2C);
        writeShort(0);
        writeShort(0);
        writeShort(width);
        writeShort(height);
        out.write(0);
        // LZW: minimum code size 8 for the 256-colour table.
        out.write(8);
        new LzwWriter(out).compress(indices);
        frames++;
    }

    public void finish() throws IOException {
        if (finished) return;
        finished = true;
        out.write(0x3B);
        out.flush();
    }

    private void writeShort(int v) throws IOException {
        out.write(v & 0xFF);
        out.write((v >> 8) & 0xFF);
    }

    /**
     * The GIF LZW compressor: variable-length codes from
     * (min code size + 1) up to 12 bits, clear code at the
     * start and whenever the dictionary fills, output packed
     * into sub-blocks of at most 255 bytes.
     */
    private static final class LzwWriter {
        private static final int MAX_CODES = 4096;

        private final OutputStream out;
        private final byte[] block = new byte[255];
        private int blockLen;
        private long bitBuffer;
        private int bitCount;

        LzwWriter(OutputStream out) {
            this.out = out;
        }

        void compress(byte[] indices) throws IOException {
            final int minCodeSize = 8;
            final int clear = 1 << minCodeSize;      // 256
            final int eoi = clear + 1;               // 257
            int nextCode = eoi + 1;
            int codeSize = minCodeSize + 1;
            Map<Integer, Integer> dict = new HashMap<>();
            emit(clear, codeSize);
            int prefix = indices[0] & 0xFF;
            for (int i = 1; i < indices.length; i++) {
                int k = indices[i] & 0xFF;
                int key = (prefix << 8) | k;
                Integer existing = dict.get(key);
                if (existing != null) {
                    prefix = existing;
                    continue;
                }
                emit(prefix, codeSize);
                dict.put(key, nextCode++);
                if (nextCode > (1 << codeSize) - 1 && codeSize < 12) {
                    codeSize++;
                }
                if (nextCode >= MAX_CODES) {
                    emit(clear, codeSize);
                    dict.clear();
                    nextCode = eoi + 1;
                    codeSize = minCodeSize + 1;
                }
                prefix = k;
            }
            emit(prefix, codeSize);
            emit(eoi, codeSize);
            // Flush the bit buffer, then close the sub-blocks.
            if (bitCount > 0) {
                pushByte((int) (bitBuffer & 0xFF));
                bitBuffer = 0;
                bitCount = 0;
            }
            if (blockLen > 0) flushBlock();
            out.write(0); // block terminator
        }

        private void emit(int code, int size) throws IOException {
            bitBuffer |= ((long) code) << bitCount;
            bitCount += size;
            while (bitCount >= 8) {
                pushByte((int) (bitBuffer & 0xFF));
                bitBuffer >>>= 8;
                bitCount -= 8;
            }
        }

        private void pushByte(int b) throws IOException {
            block[blockLen++] = (byte) b;
            if (blockLen == 255) flushBlock();
        }

        private void flushBlock() throws IOException {
            out.write(blockLen);
            out.write(block, 0, blockLen);
            blockLen = 0;
        }
    }
}
