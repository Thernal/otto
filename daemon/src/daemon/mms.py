# /// script
# requires-python = ">=3.10,<3.13"
# dependencies = ["torch==2.15.0", "transformers==5.22.1", "numpy==2.5.4"]
# ///
"""otto's offline voice for `tts`: Meta's MMS-TTS for Azerbaijani, run by uv, which keeps its packages.

Reads a sentence a line from stdin, speaks each with a pause after it and writes one 16-bit mono WAV to the path in
argv[1]. `--fetch` only loads the model, for `otto install`; the daemon runs it offline after that.
"""
import sys
import wave

import numpy
import torch
from transformers import AutoTokenizer, VitsModel

MODEL = "facebook/mms-tts-azj-script_latin"
PAUSE_SECONDS = 0.3


def main():
    tokenizer = AutoTokenizer.from_pretrained(MODEL)
    model = VitsModel.from_pretrained(MODEL)
    if sys.argv[1] == "--fetch":
        return
    # VITS draws its durations and noise at random: the same message sounds the same each time.
    torch.manual_seed(0)
    rate = model.config.sampling_rate
    pause = numpy.zeros(int(rate * PAUSE_SECONDS), dtype=numpy.float32)
    parts = []
    for line in sys.stdin.read().splitlines():
        inputs = tokenizer(line.strip(), return_tensors="pt")
        if inputs["input_ids"].shape[1] == 0:
            continue
        with torch.no_grad():
            parts += [model(**inputs).waveform[0].numpy(), pause]
    if not parts:
        sys.exit("nothing to say")
    audio = numpy.clip(numpy.concatenate(parts), -1.0, 1.0)
    with wave.open(sys.argv[1], "wb") as out:
        out.setnchannels(1)
        out.setsampwidth(2)
        out.setframerate(rate)
        out.writeframes((audio * 32767).astype("<i2").tobytes())


main()
