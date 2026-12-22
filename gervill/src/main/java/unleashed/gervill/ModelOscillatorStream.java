/*
 * Copyright (c) 2007, Oracle and/or its affiliates. All rights reserved.
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS FILE HEADER.
 *
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License version 2 only, as
 * published by the Free Software Foundation.  Oracle designates this
 * particular file as subject to the "Classpath" exception as provided
 * by Oracle in the LICENSE file that accompanied this code.
 *
 * This code is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE.  See the GNU General Public License
 * version 2 for more details (a copy is included in the LICENSE file that
 * accompanied this code).
 *
 * You should have received a copy of the GNU General Public License version
 * 2 along with this work; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin St, Fifth Floor, Boston, MA 02110-1301 USA.
 *
 * Please contact Oracle, 500 Oracle Parkway, Redwood Shores, CA 94065 USA
 * or visit www.oracle.com if you need additional information or have any
 * questions.
 */

/*
 * Modified for the Sonic Unleashed Java port (Android), December 2026: copied from OpenJDK 21.0.13.1
 * (java.desktop), package renamed from com.sun.media.sound / javax.sound.* to unleashed.gervill /
 * unleashed.gervill.midi / unleashed.gervill.sampled; other changes, if any, are listed in
 * gervill/README.md. Still under the GNU General Public License version 2 with the Classpath
 * exception, as the header above says (gervill/LICENSE).
 */

package unleashed.gervill;

import java.io.IOException;

import unleashed.gervill.midi.MidiChannel;
import unleashed.gervill.midi.VoiceStatus;

/**
 * This interface is used for audio streams from ModelOscillator.
 *
 * @author Karl Helgason
 */
public interface ModelOscillatorStream {

    void setPitch(float pitch); // Pitch is in cents!

    void noteOn(MidiChannel channel, VoiceStatus voice, int noteNumber,
                int velocity);

    void noteOff(int velocity);

    int read(float[][] buffer, int offset, int len) throws IOException;

    void close() throws IOException;
}
