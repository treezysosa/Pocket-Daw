package studio.pocket;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import javax.sound.midi.MidiEvent;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Sequence;
import javax.sound.midi.ShortMessage;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

/** Cross-check the Android-independent codec against the JDK SMF implementation. */
public class MidiInteropTest {
    @Test public void javaSoundReadsBothFormats() throws Exception {
        var notes = List.of(
            new Note(0, 960, 60, 73, 1, 0, 0, 0, false),
            new Note(0, 960, 64, 89, 2, 0, 0, 0, false));
        for (int type : new int[]{0, 1}) {
            var bytes = new ByteArrayOutputStream();
            Midi.INSTANCE.write(bytes, notes, 120, 4, type);
            var file = new ByteArrayInputStream(bytes.toByteArray());
            assertEquals(type, MidiSystem.getMidiFileFormat(file).getType());
            file.reset();
            Sequence parsed = MidiSystem.getSequence(file);
            assertEquals(960, parsed.getResolution());
            assertEquals(960L, parsed.getTickLength());
            assertEquals(type == 0 ? 1 : 3, parsed.getTracks().length);
            int attacks = 0;
            for (var track : parsed.getTracks()) {
                for (int i = 0; i < track.size(); i++) {
                    if (track.get(i).getMessage() instanceof ShortMessage msg &&
                            msg.getCommand() == ShortMessage.NOTE_ON) {
                        var note = notes.get(msg.getChannel() - 1);
                        assertEquals(note.getKey(), msg.getData1());
                        assertEquals(note.getVelocity(), msg.getData2());
                        attacks++;
                    }
                }
            }
            assertEquals(2, attacks);
        }
    }

    @Test public void readsJavaSoundFiles() throws Exception {
        for (int type : new int[]{0, 1}) {
            Sequence seq = new Sequence(Sequence.PPQ, 480);
            var track = seq.createTrack();
            track.add(new MidiEvent(new ShortMessage(ShortMessage.NOTE_ON, 5, 72, 101), 240));
            track.add(new MidiEvent(new ShortMessage(ShortMessage.NOTE_OFF, 5, 72, 0), 720));
            var out = new ByteArrayOutputStream();
            MidiSystem.write(seq, type, out);
            assertEquals(List.of(new Note(480, 960, 72, 101, 5, 0, 0, 0, false)),
                Midi.INSTANCE.read(new ByteArrayInputStream(out.toByteArray())));
        }
    }
}
