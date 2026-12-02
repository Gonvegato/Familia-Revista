# Un PDF de novela para probar el lector con el texto adaptado: seis capítulos largos, con su índice (marcadores).
# Uso: python3 crear_pdf.py  → /tmp/lt/t.pdf
import os
from reportlab.lib.pagesizes import A5
from reportlab.lib.styles import getSampleStyleSheet, ParagraphStyle
from reportlab.platypus import SimpleDocTemplate, Paragraph, PageBreak, Spacer

FRASES = ["El viento bajaba de las cumbres cuando la columna alcanzó el vado.", "Nadie habló durante un buen rato.",
          "La ciudad quedaba a dos días de marcha y el río venía crecido por las lluvias del otoño.",
          "—No cruzaremos hoy —dijo el capitán, sin apartar la vista de la otra orilla.",
          "Los hombres dejaron los fardos en el suelo y encendieron una hoguera pequeña, al abrigo de las rocas.",
          "Al caer la noche, el frío se metió entre las mantas y nadie durmió del todo."]

class Doc(SimpleDocTemplate):
    def afterFlowable(self, f):
        if getattr(f, 'cap', None):
            self.canv.bookmarkPage(f.cap); self.canv.addOutlineEntry(f.getPlainText(), f.cap, 0, False)

os.makedirs('/tmp/lt', exist_ok=True)
e = getSampleStyleSheet(); cuerpo = ParagraphStyle('c', parent=e['BodyText'], fontSize=10.5, leading=14, firstLineIndent=14, alignment=4)
partes = []
for c in range(1, 7):
    t = Paragraph(f'Capítulo {c}', e['Heading1']); t.cap = f'cap{c}'; partes += [t, Spacer(1, 12)]
    for p in range(60):
        partes.append(Paragraph(' '.join(FRASES[(p + i + c) % len(FRASES)] for i in range(5)) + f' (párrafo {p + 1} del capítulo {c}).', cuerpo))
    partes.append(PageBreak())
Doc('/tmp/lt/t.pdf', pagesize=A5, leftMargin=42, rightMargin=42, topMargin=48, bottomMargin=48, title='Novela de prueba', author='Lyra').build(partes)
print('/tmp/lt/t.pdf', os.path.getsize('/tmp/lt/t.pdf'), 'bytes')
