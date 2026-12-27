// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;

import java.io.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HurricaneBurstTest {
    record Point(double x, double y, double z) {}
    private static List<Point> points(HurricaneBurst burst) {
        List<Point> all = new ArrayList<>();
        if (burst != null) burst.emit((x,y,z) -> all.add(new Point(x,y,z)));
        return all;
    }

    @Test void rangeAndRoundTrip() throws IOException {
        for (double height : new double[]{2, 8, 16, 325}) {
            var burst = new HurricaneBurst(3, 2, -1, height, 37, 48);
            var audience = burst.audience();
            assertEquals(Math.clamp((int)(height * 15),120,800),burst.size());
            for (double d : new double[]{0,.5,30.5,31.5,32.5,40.5,100.5,500.5}) {
                var expected = points(burst).stream().filter(p -> {
                    double x = p.x - d, y = p.y - .5, z = p.z - .5;
                    return x*x + y*y + z*z < 1024;
                }).toList();
                var subset = audience.near(d,.5,.5);
                assertEquals(expected, points(subset));
                if (subset == null) continue;
                var bytes = new ByteArrayOutputStream();
                subset.write(new DataOutputStream(bytes));
                var decoded = HurricaneBurst.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
                assertEquals(expected, points(decoded));
                assertEquals(expected.stream().filter(p -> p.y < 6).toList(),
                        points(decoded.clipped((x,y,z) -> y < 6)));
            }
        }
    }
}
