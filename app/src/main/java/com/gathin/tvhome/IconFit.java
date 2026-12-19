package com.gathin.tvhome;

/** Geometry and colour sampling for packages without curated artwork. */
final class IconFit {
    final int left, top, right, bottom, surface;
    final float x, y, scale;

    IconFit(int[] pixels, int size) {
        int l = size, t = size, r = 0, b = 0;
        long[] ranks = new long[64];
        long[] red = new long[64], green = new long[64], blue = new long[64];
        long weight = 0, sx = 0, sy = 0, luminance = 0;
        int best = 0;
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i], a = p >>> 24;
            if (a < 40) continue;
            int u = i % size, v = i / size;
            l = Math.min(l,u);
            r = Math.max(r,u+1);
            t = Math.min(t,v);
            b = Math.max(b,v+1);
            weight += a;
            sx += u*a;
            sy += v*a;
            int cr = p >> 16 & 255, cg = p >> 8 & 255, cb = p & 255;
            luminance += (long) a * (54*cr + 183*cg + 19*cb);
            int bucket = (cr >> 6)*16 + (cg >> 6)*4 + (cb >> 6);
            int spread = Math.max(cr,Math.max(cg,cb)) - Math.min(cr,Math.min(cg,cb));
            long score = (long) a * (20 + spread);
            ranks[bucket] += score;
            red[bucket] += cr*score;
            green[bucket] += cg*score;
            blue[bucket] += cb*score;
            if (ranks[bucket] > ranks[best]) best = bucket;
        }
        if (weight == 0) throw new IllegalArgumentException("Empty application icon");
        left=l; top=t; right=r; bottom=b;
        scale = Math.min(252f/(r-l), 142f/(b-t));
        float dx = ((r+l-1)*.5f - (float)sx/weight)*scale*.28f;
        float dy = ((t+b-1)*.5f - (float)sy/weight)*scale*.28f;
        x = 160f + Math.max(-9f,Math.min(9f,dx));
        y = 90f + Math.max(-6f,Math.min(6f,dy));
        int base = luminance < weight*256*104 ? 145 : 18;
        int mix = base == 145 ? 64 : 82;
        surface = 0xff000000 | (base+(int)(red[best]*mix/ranks[best]/255)) << 16
                | (base+(int)(green[best]*mix/ranks[best]/255)) << 8
                | (base+(int)(blue[best]*mix/ranks[best]/255));
    }
}
