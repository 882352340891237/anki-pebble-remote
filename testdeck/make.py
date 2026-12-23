#!/usr/bin/env python3
"""Makes the throwaway "Pocket Test" deck and its spoken wording (helper/assets/scripts.tsv).

Needs `pip install genanki`. The note ids are fixed, because pocket mode finds a card's spoken
version by its note id and template number.
"""
import os
import sqlite3
import tempfile
import zipfile

import genanki

HERE = os.path.dirname(os.path.abspath(__file__))
FIRST_NOTE = 1797900000  # seconds; genanki turns it into milliseconds

ONE = genanki.Model(1797900101, "Pocket Test (one way)", fields=[{"name": "Front"}, {"name": "Back"}],
                    templates=[{"name": "Card 1", "qfmt": "{{Front}}", "afmt": "{{FrontSide}}<hr id=answer>{{Back}}"}],
                    css=".card{font-size:24px;text-align:center}")
TWO = genanki.Model(1797900102, "Pocket Test (both ways)", fields=[{"name": "Front"}, {"name": "Back"}],
                    templates=[{"name": "Card 1", "qfmt": "{{Front}}", "afmt": "{{FrontSide}}<hr id=answer>{{Back}}"},
                               {"name": "Card 2", "qfmt": "{{Back}}", "afmt": "{{FrontSide}}<hr id=answer>{{Front}}"}],
                    css=".card{font-size:24px;text-align:center}")

# (front, back, [(spoken question, spoken answer) for each card])
NOTES = [
    ("la linterna (nf)", "torch, flashlight", [
        ("es:la linterna", "en:torch, or flashlight"),
        ("en:torch, or flashlight", "es:la linterna")]),
    ("el paraguas (nm)", "umbrella", [
        ("es:el paraguas", "en:umbrella"),
        ("en:umbrella", "es:el paraguas")]),
    ("rápido (adj)", "fast, quick (not veloz)", [
        ("es:rápido", "en:fast, or quick"),
        ("en:fast, or quick. Hint: not|es:veloz.", "es:rápido")]),
    ("⊙ Ahora mismo, ⊙<br>nosotros […cantar…] (una canción)", "cantamos", [
        ("es:Ahora mismo, nosotros. Verbo: cantar. Una canción.", "es:cantamos.|p:300|es:Nosotros cantamos una canción.")]),
    ("→ En el futuro, →<br>ella […viajar…] (a Perú)", "viajará", [
        ("es:En el futuro, ella. Verbo: viajar. A Perú.", "es:viajará.|p:300|es:Ella viajará a Perú.")]),
    ("16:45", "Son las cinco menos cuarto", [
        ("en:How do you say the time, quarter to five?", "es:Son las cinco menos cuarto.")]),
    ("1.250", "mil doscientos cincuenta", [
        ("en:How do you say the number one thousand, two hundred and fifty?", "es:mil doscientos cincuenta")]),
    ("Primary colours (3)", "- red<br>- yellow<br>- blue", [
        ("en:What are the primary colours? Three answers.", "en:One, red.|p:300|en:Two, yellow.|p:300|en:Three, blue.")]),
    ("H2O", "water: 2x hydrogen + 1x oxygen", [
        ("en:What is H 2 O?", "en:Water. Two hydrogen atoms and one oxygen atom.")]),
    ("°C → °F ?", "x 9/5, + 32<br>(100C = 212F)", [
        ("en:How do you turn Celsius into Fahrenheit?",
         "en:Multiply by nine fifths, then add thirty two.|p:300|en:For example, one hundred Celsius is two hundred and twelve Fahrenheit.")]),
    ("\"I left my keys at home\" (dejar)", "Dejé mis llaves en casa.", [
        ("en:How do you say: I left my keys at home? Use the verb|es:dejar.", "es:Dejé mis llaves en casa.")]),
    ("ser vs estar: which for location?", "estar (but ser for events: la fiesta es aquí)", [
        ("es:Ser|en:or|es:estar,|en:which one do you use for location?",
         "es:Estar.|p:300|en:But use|es:ser|en:for where an event happens, as in|es:la fiesta es aquí.")]),
]


def main():
    deck = genanki.Deck(1797900100, "Pocket Test")
    for i, (front, back, spoken) in enumerate(NOTES):
        model = TWO if len(spoken) == 2 else ONE
        note = genanki.Note(model=model, fields=[front, back], guid="pocket-test-%d" % i)
        deck.add_note(note)
    out = os.path.join(HERE, "Pocket-Test.apkg")
    genanki.Package(deck).write_to_file(out, timestamp=FIRST_NOTE)
    # genanki numbers notes and cards upwards from the timestamp: read back what each note got.
    lines = []
    with tempfile.TemporaryDirectory() as tmp:
        db = sqlite3.connect(zipfile.ZipFile(out).extract("collection.anki2", tmp))
        for nid, guid in db.execute("select id, guid from notes order by id"):
            for ord_, (q, a) in enumerate(NOTES[int(guid.split("-")[-1])][2]):
                lines.append("%d\t%d\t%s\t%s" % (nid, ord_, q, a))
        db.close()
    with open(os.path.join(HERE, "../helper/assets/scripts.tsv"), "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print(out, len(lines), "cards")


if __name__ == "__main__":
    main()
