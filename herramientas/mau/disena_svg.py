#!/usr/bin/env python3
"""
Genera los 12 SVG rediseñados de Mau en docs/mau/svg/mau-*.svg.
Todos los trazos se emiten como <path> (o <circle>/<ellipse> simples sin transform) compatibles con
herramientas/mau/genera_dibujos.py y MauTest.losTrazosSonPathsValidos.
Uso: python3 -I herramientas/mau/disena_svg.py
"""
import math
import os

RAIZ = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SVG_DIR = os.path.join(RAIZ, "docs", "mau", "svg")

PELO = "#141414"
LUZ = "#252222"
LUZ_PATA = "#342F2F"
OREJA_INT = "#4E3436"
OREJA_SOMBRA = "#352224"
OJO = "#E8C34A"
OJO_SOMBRA = "#CFA228"
BRILLO = "#FFFFFF"
NARIZ = "#A66062"
BOCA = "#6B6262"
BIGOTE = "#756E6E"
CONTORNO = "#433E3E"
CREMA = "#F8F0D4"
LIBRO = "#8A5252"
CASCABEL_RANURA = "#8C6812"
LENTE_BRILLO = "#58B598"


def _fmt(v):
    return f"{v:.2f}".rstrip("0").rstrip(".") if isinstance(v, float) else str(v)


def _rot(x, y, cx, cy, deg):
    if deg == 0:
        return x, y
    rad = math.radians(deg)
    c, s = math.cos(rad), math.sin(rad)
    dx, dy = x - cx, y - cy
    return cx + dx * c - dy * s, cy + dx * s + dy * c


def circle_path(cx, cy, r):
    return f"M{_fmt(cx - r)} {_fmt(cy)}A{_fmt(r)} {_fmt(r)} 0 1 0 {_fmt(cx + r)} {_fmt(cy)}A{_fmt(r)} {_fmt(r)} 0 1 0 {_fmt(cx - r)} {_fmt(cy)}Z"


def ellipse_path(cx, cy, rx, ry, deg=0, cx_rot=0, cy_rot=0):
    if deg == 0:
        return f"M{_fmt(cx - rx)} {_fmt(cy)}A{_fmt(rx)} {_fmt(ry)} 0 1 0 {_fmt(cx + rx)} {_fmt(cy)}A{_fmt(rx)} {_fmt(ry)} 0 1 0 {_fmt(cx - rx)} {_fmt(cy)}Z"
    pts = []
    steps = 16
    for i in range(steps):
        ang = 2 * math.pi * i / steps
        px = cx + rx * math.cos(ang)
        py = cy + ry * math.sin(ang)
        rxp, ryp = _rot(px, py, cx_rot, cy_rot, deg)
        pts.append(f"{_fmt(rxp)} {_fmt(ryp)}")
    return "M" + "L".join(pts) + "Z"


def rot_path_tokens(coords, cx, cy, deg):
    out = []
    for x, y in coords:
        rx, ry = _rot(x, y, cx, cy, deg)
        out.append(f"{_fmt(rx)} {_fmt(ry)}")
    return out


def p_cubic(pts, cx=0, cy=0, deg=0, close=True):
    """pts: (start, [(c1, c2, end), ...])"""
    s = _rot(*pts[0], cx, cy, deg)
    d = [f"M{_fmt(s[0])} {_fmt(s[1])}"]
    for c1, c2, e in pts[1]:
        p1 = _rot(*c1, cx, cy, deg)
        p2 = _rot(*c2, cx, cy, deg)
        pe = _rot(*e, cx, cy, deg)
        d.append(f"C{_fmt(p1[0])} {_fmt(p1[1])} {_fmt(p2[0])} {_fmt(p2[1])} {_fmt(pe[0])} {_fmt(pe[1])}")
    if close:
        d.append("Z")
    return "".join(d)


def p_quad(pts, cx=0, cy=0, deg=0, close=False):
    s = _rot(*pts[0], cx, cy, deg)
    d = [f"M{_fmt(s[0])} {_fmt(s[1])}"]
    for c, e in pts[1]:
        pc = _rot(*c, cx, cy, deg)
        pe = _rot(*e, cx, cy, deg)
        d.append(f"Q{_fmt(pc[0])} {_fmt(pc[1])} {_fmt(pe[0])} {_fmt(pe[1])}")
    if close:
        d.append("Z")
    return "".join(d)


def p_line(a, b, cx=0, cy=0, deg=0):
    pa = _rot(*a, cx, cy, deg)
    pb = _rot(*b, cx, cy, deg)
    return f"M{_fmt(pa[0])} {_fmt(pa[1])}L{_fmt(pb[0])} {_fmt(pb[1])}"


# Geometría base de la cabeza centrada en (100, 82) respecto al pivote base (100, 112)
HEAD_SHAPE = (
    (100, 47),
    [
        ((126, 47), (144, 59), (144, 80)),
        ((144, 101), (126, 115), (100, 115)),
        ((74, 115), (56, 101), (56, 80)),
        ((56, 59), (74, 47), (100, 47)),
    ],
)

EAR_L_OUT = (
    (59, 73),
    [
        ((54, 52), (55, 29), (58, 22)),
        ((60, 18), (65, 19), (72, 26)),
        ((81, 34), (90, 44), (96, 50)),
        ((83, 56), (69, 64), (59, 73)),
    ],
)

EAR_L_IN = (
    (64, 61),
    [
        ((62, 47), (62, 34), (64, 29)),
        ((65, 27), (68, 28), (72, 33)),
        ((78, 39), (83, 45), (87, 50)),
        ((79, 54), (70, 58), (64, 61)),
    ],
)

EAR_R_OUT = (
    (141, 73),
    [
        ((146, 52), (145, 29), (142, 22)),
        ((140, 18), (135, 19), (128, 26)),
        ((119, 34), (110, 44), (104, 50)),
        ((117, 56), (131, 64), (141, 73)),
    ],
)

EAR_R_IN = (
    (136, 61),
    [
        ((138, 47), (138, 34), (136, 29)),
        ((135, 27), (132, 28), (128, 33)),
        ((122, 39), (117, 45), (113, 50)),
        ((121, 54), (130, 58), (136, 61)),
    ],
)

TORSO_SHAPE = (
    (79, 108),
    [
        ((74, 126), (70, 142), (69, 158)),
        ((57, 168), (54, 188), (56, 201)),
        ((57, 210), (61, 214), (68, 214)),
        ((100, 214), (132, 214), (132, 214)),
        ((139, 214), (143, 210), (144, 201)),
        ((146, 188), (143, 168), (131, 158)),
        ((130, 142), (126, 126), (121, 108)),
    ],
)

TORSO_ESPALDA = (
    (78, 108),
    [
        ((72, 126), (65, 145), (60, 164)),
        ((54, 182), (54, 198), (57, 206)),
        ((59, 211), (64, 214), (72, 214)),
        ((100, 214), (128, 214), (128, 214)),
        ((136, 214), (141, 211), (143, 206)),
        ((146, 198), (146, 182), (140, 164)),
        ((135, 145), (128, 126), (122, 108)),
    ],
)

COLA_STD = "M138 206C166 206 177 183 171 159C167 144 167 128 180 124"


def shift_pts(pts, dx, dy):
    s = (pts[0][0] + dx, pts[0][1] + dy)
    segs = [((c1[0] + dx, c1[1] + dy), (c2[0] + dx, c2[1] + dy), (e[0] + dx, e[1] + dy)) for c1, c2, e in pts[1]]
    return s, segs


def head_bundle(
    dx=0,
    dy=0,
    deg=0,
    cx=100,
    cy=86,
    eye_mode="normal",  # normal | dilated | relaxed | down | squint_happy | closed_only
    mouth="smile",      # smile | open_happy | purr | yawn | none
    glasses=False,
    bashful_ears=False,
    face_front=True,
    gaze_dx=0,
    gaze_dy=0,
):
    """Devuelve (contorno_cabeza_svg, grupo_cabeza_svg)."""
    ox, oy = cx, cy
    h_shape = shift_pts(HEAD_SHAPE, dx, dy)
    if bashful_ears:
        e_l_out = shift_pts((
            (60, 74),
            [((46, 62), (37, 50), (35, 43)), ((34, 39), (39, 37), (47, 40)), ((60, 44), (74, 48), (85, 51)), ((75, 58), (66, 66), (60, 74))],
        ), dx, dy)
        e_l_in = shift_pts((
            (61, 66),
            [((51, 57), (45, 49), (44, 44)), ((44, 43), (47, 42), (52, 43)), ((61, 46), (69, 49), (75, 51)), ((69, 57), (64, 62), (61, 66))],
        ), dx, dy)
        e_r_out = shift_pts((
            (140, 74),
            [((154, 62), (163, 50), (165, 43)), ((166, 39), (161, 37), (153, 40)), ((140, 44), (126, 48), (115, 51)), ((125, 58), (134, 66), (140, 74))],
        ), dx, dy)
        e_r_in = shift_pts((
            (139, 66),
            [((149, 57), (155, 49), (156, 44)), ((156, 43), (153, 42), (148, 43)), ((139, 46), (131, 49), (125, 51)), ((131, 57), (136, 62), (139, 66))],
        ), dx, dy)
    else:
        e_l_out = shift_pts(EAR_L_OUT, dx, dy)
        e_l_in = shift_pts(EAR_L_IN, dx, dy)
        e_r_out = shift_pts(EAR_R_OUT, dx, dy)
        e_r_in = shift_pts(EAR_R_IN, dx, dy)

    contorno = (
        f'<g id="contorno-cabeza">'
        f'<path d="{p_cubic(h_shape, ox, oy, deg)}" fill="{CONTORNO}" stroke="{CONTORNO}" stroke-width="5.5" stroke-linejoin="round"/>'
        f'<g id="contorno-oreja-izq"><path d="{p_cubic(e_l_out, ox, oy, deg)}" fill="{CONTORNO}" stroke="{CONTORNO}" stroke-width="6.5" stroke-linejoin="round"/></g>'
        f'<g id="contorno-oreja-der"><path d="{p_cubic(e_r_out, ox, oy, deg)}" fill="{CONTORNO}" stroke="{CONTORNO}" stroke-width="6.5" stroke-linejoin="round"/></g>'
        f'</g>'
    )

    oreja_izq = (
        f'<g id="oreja-izq">'
        f'<path d="{p_cubic(e_l_out, ox, oy, deg)}" fill="{PELO}" stroke="{PELO}" stroke-width="3" stroke-linejoin="round"/>'
        + (f'<path d="{p_cubic(e_l_in, ox, oy, deg)}" fill="{OREJA_INT}"/>' if face_front
           else f'<path d="{p_quad(((61 + dx, 55 + dy), [((58 + dx, 36 + dy), (60 + dx, 25 + dy))]), ox, oy, deg)}" fill="none" stroke="{LUZ}" stroke-width="1.6" stroke-linecap="round"/>')
        + '</g>'
    )
    oreja_der = (
        f'<g id="oreja-der">'
        f'<path d="{p_cubic(e_r_out, ox, oy, deg)}" fill="{PELO}" stroke="{PELO}" stroke-width="3" stroke-linejoin="round"/>'
        + (f'<path d="{p_cubic(e_r_in, ox, oy, deg)}" fill="{OREJA_INT}"/>' if face_front
           else f'<path d="{p_quad(((139 + dx, 55 + dy), [((142 + dx, 36 + dy), (140 + dx, 25 + dy))]), ox, oy, deg)}" fill="none" stroke="{LUZ}" stroke-width="1.6" stroke-linecap="round"/>')
        + '</g>'
    )

    if not face_front:
        whiskers = (
            f'<path d="'
            f'{p_quad(((56 + dx, 96 + dy), [((49 + dx, 95 + dy), (43 + dx, 94 + dy))]), ox, oy, deg)}'
            f'{p_quad(((56 + dx, 101 + dy), [((50 + dx, 102.5 + dy), (45 + dx, 104 + dy))]), ox, oy, deg)}'
            f'{p_quad(((144 + dx, 96 + dy), [((151 + dx, 95 + dy), (157 + dx, 94 + dy))]), ox, oy, deg)}'
            f'{p_quad(((144 + dx, 101 + dy), [((150 + dx, 102.5 + dy), (155 + dx, 104 + dy))]), ox, oy, deg)}'
            f'" fill="none" stroke="{BIGOTE}" stroke-width="1.2" stroke-linecap="round"/>'
        )
        cabeza = (
            f'<g id="cabeza">{oreja_izq}{oreja_der}'
            f'<path d="{p_cubic(h_shape, ox, oy, deg)}" fill="{PELO}"/>'
            f'<path d="{p_quad(((84 + dx, 55 + dy), [((100 + dx, 52 + dy), (116 + dx, 55 + dy))]), ox, oy, deg)}" fill="none" stroke="{LUZ}" stroke-width="2" stroke-linecap="round"/>'
            f'{whiskers}</g>'
        )
        return contorno, cabeza

    # Ojos suaves y cálidos en (78.5, 81) y (121.5, 81)
    ex_l, ey_l = 78.5 + dx, 80.5 + dy
    ex_r, ey_r = 121.5 + dx, 80.5 + dy
    er_x, er_y = 11.4, 11.8

    eye_parts_open = []
    for ex, ey in ((ex_l, ey_l), (ex_r, ey_r)):
        # Iris dorado almendrado-redondeado (suave oval)
        eye_parts_open.append(f'<path d="{ellipse_path(ex, ey, er_x, er_y, deg, ox, oy)}" fill="{OJO}"/>')
        # Sombra superior suave de profundidad en ámbar dorado
        shade = (
            (ex - er_x + 1.0, ey - 2.5),
            [((ex - 6, ey - er_y - 0.5), (ex + 6, ey - er_y - 0.5), (ex + er_x - 1.0, ey - 2.5)),
             ((ex + 5, ey - 7.5), (ex - 5, ey - 7.5), (ex - er_x + 1.0, ey - 2.5))],
        )
        eye_parts_open.append(f'<path d="{p_cubic(shade, ox, oy, deg)}" fill="{OJO_SOMBRA}"/>')

        # Pupila según emoción
        if eye_mode == "dilated":
            prx, pry = 6.2, 8.2
        elif eye_mode == "relaxed":
            prx, pry = 4.5, 7.0
        elif eye_mode == "down":
            prx, pry = 4.6, 7.6
        else:
            prx, pry = 4.4, 7.8

        px = ex + gaze_dx
        py = ey + 0.5 + gaze_dy
        eye_parts_open.append(f'<path d="{ellipse_path(px, py, prx, pry, deg, ox, oy)}" fill="{PELO}"/>')

        # Parpado superior curvo amable en ronroneo (sin línea recta enfadada)
        if eye_mode == "relaxed":
            lid = (
                (ex - 12.2, ey - 3.0),
                [((ex - 7, ey - 14.5), (ex + 7, ey - 14.5), (ex + 12.2, ey - 3.0)),
                 ((ex + 6, ey - 7.2), (ex - 6, ey - 7.2), (ex - 12.2, ey - 3.0))],
            )
            eye_parts_open.append(f'<path d="{p_cubic(lid, ox, oy, deg)}" fill="{PELO}"/>')

        # Doble brillo blanco expresivo
        b1x, b1y = _rot(px + 3.4, py - 3.8, ox, oy, deg)
        b2x, b2y = _rot(px - 3.2, py + 3.4, ox, oy, deg)
        b1r = 2.8 if eye_mode == "dilated" else 2.4
        eye_parts_open.append(f'<path d="{circle_path(b1x, b1y, b1r)}" fill="{BRILLO}"/>')
        eye_parts_open.append(f'<path d="{circle_path(b2x, b2y, 1.15)}" fill="{BRILLO}"/>')

    if eye_mode == "squint_happy":
        cl_l = p_quad(((68 + dx, 84 + dy), [((78.5 + dx, 73 + dy), (89 + dx, 84 + dy))]), ox, oy, deg)
        cl_r = p_quad(((111 + dx, 84 + dy), [((121.5 + dx, 73 + dy), (132 + dx, 84 + dy))]), ox, oy, deg)
    else:
        # Pestaña serena en arco suave hacia abajo con rabito feliz
        cl_l = p_quad(((67.5 + dx, 81 + dy), [((78.5 + dx, 89.5 + dy), (89.5 + dx, 81 + dy))]), ox, oy, deg)
        cl_r = p_quad(((110.5 + dx, 81 + dy), [((121.5 + dx, 89.5 + dy), (132.5 + dx, 81 + dy))]), ox, oy, deg)

    if eye_mode in ("closed_only", "squint_happy"):
        ojos_abiertos = f'<g id="ojos-abiertos" opacity="0">{"".join(eye_parts_open)}</g>'
        ojos_cerrados = f'<g id="ojos-cerrados"><path d="{cl_l}{cl_r}" fill="none" stroke="{OJO}" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/></g>'
    else:
        ojos_abiertos = f'<g id="ojos-abiertos">{"".join(eye_parts_open)}</g>'
        ojos_cerrados = f'<g id="ojos-cerrados" opacity="0"><path d="{cl_l}{cl_r}" fill="none" stroke="{OJO}" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/></g>'

    # Naricita redondeada baya suave
    nariz_pts = (
        (100 + dx, 99.8 + dy),
        [
            ((97.2 + dx, 99.6 + dy), (95.4 + dx, 96.4 + dy), (96.0 + dx, 95.0 + dy)),
            ((96.8 + dx, 93.8 + dy), (103.2 + dx, 93.8 + dy), (104.0 + dx, 95.0 + dy)),
            ((104.6 + dx, 96.4 + dy), (102.8 + dx, 99.6 + dy), (100 + dx, 99.8 + dy)),
        ],
    )
    nariz_svg = f'<path d="{p_cubic(nariz_pts, ox, oy, deg)}" fill="{NARIZ}"/>'

    # Boquita felina según humor
    if mouth == "smile":
        boca_svg = (
            f'<path d="{p_line((100 + dx, 99.5 + dy), (100 + dx, 102.2 + dy), ox, oy, deg)}'
            f'{p_quad(((100 + dx, 102.2 + dy), [((97 + dx, 105.8 + dy), (93 + dx, 103.0 + dy))]), ox, oy, deg)}'
            f'{p_quad(((100 + dx, 102.2 + dy), [((103 + dx, 105.8 + dy), (107 + dx, 103.0 + dy))]), ox, oy, deg)}" '
            f'fill="none" stroke="{BOCA}" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"/>'
        )
    elif mouth == "purr":
        boca_svg = (
            f'<path d="{p_quad(((93 + dx, 102 + dy), [((96.5 + dx, 106.5 + dy), (100 + dx, 102.5 + dy)), ((103.5 + dx, 106.5 + dy), (107 + dx, 102 + dy))]), ox, oy, deg)}" '
            f'fill="none" stroke="{BOCA}" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/>'
        )
    elif mouth == "open_happy":
        boca_cav = (
            (93.5 + dx, 100.5 + dy),
            [
                ((97 + dx, 99 + dy), (103 + dx, 99 + dy), (106.5 + dx, 100.5 + dy)),
                ((107.2 + dx, 109 + dy), (103.8 + dx, 112.5 + dy), (100 + dx, 112.5 + dy)),
                ((96.2 + dx, 112.5 + dy), (92.8 + dx, 109 + dy), (93.5 + dx, 100.5 + dy)),
            ],
        )
        lengua = (
            (96.4 + dx, 108.5 + dy),
            [
                ((100 + dx, 106.2 + dy), (100 + dx, 106.2 + dy), (103.6 + dx, 108.5 + dy)),
                ((102.5 + dx, 112 + dy), (97.5 + dx, 112 + dy), (96.4 + dx, 108.5 + dy)),
            ],
        )
        boca_svg = (
            f'<path d="{p_cubic(boca_cav, ox, oy, deg)}" fill="{OREJA_INT}"/>'
            f'<path d="{p_cubic(lengua, ox, oy, deg)}" fill="{NARIZ}"/>'
            f'<path d="{p_quad(((92.5 + dx, 100 + dy), [((96.5 + dx, 103.2 + dy), (100 + dx, 100.2 + dy)), ((103.5 + dx, 103.2 + dy), (107.5 + dx, 100 + dy))]), ox, oy, deg)}" '
            f'fill="none" stroke="{BOCA}" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round"/>'
        )
    elif mouth == "yawn":
        yawn_cav = (
            (92.0 + dx, 96.5 + dy),
            [
                ((96 + dx, 94.5 + dy), (104 + dx, 94.5 + dy), (108.0 + dx, 96.5 + dy)),
                ((109.2 + dx, 106.5 + dy), (104.5 + dx, 112.2 + dy), (100.0 + dx, 112.2 + dy)),
                ((95.5 + dx, 112.2 + dy), (90.8 + dx, 106.5 + dy), (92.0 + dx, 96.5 + dy)),
            ],
        )
        yawn_tongue = (
            (95.5 + dx, 107.0 + dy),
            [
                ((100 + dx, 104.2 + dy), (100 + dx, 104.2 + dy), (104.5 + dx, 107.0 + dy)),
                ((103.2 + dx, 111.5 + dy), (96.8 + dx, 111.5 + dy), (95.5 + dx, 107.0 + dy)),
            ],
        )
        # Naricita sube un poquito durante el bostezo
        nariz_yawn = (
            (100 + dx, 93.2 + dy),
            [
                ((97.4 + dx, 93.0 + dy), (95.8 + dx, 90.2 + dy), (96.4 + dx, 89.0 + dy)),
                ((97.2 + dx, 88.0 + dy), (102.8 + dx, 88.0 + dy), (103.6 + dx, 89.0 + dy)),
                ((104.2 + dx, 90.2 + dy), (102.6 + dx, 93.0 + dy), (100 + dx, 93.2 + dy)),
            ],
        )
        nariz_svg = f'<path d="{p_cubic(nariz_yawn, ox, oy, deg)}" fill="{NARIZ}"/>'
        f_l = "M" + "L".join(rot_path_tokens([(94.0 + dx, 96.2 + dy), (96.8 + dx, 96.2 + dy), (95.4 + dx, 99.4 + dy)], ox, oy, deg)) + "Z"
        f_r = "M" + "L".join(rot_path_tokens([(103.2 + dx, 96.2 + dy), (106.0 + dx, 96.2 + dy), (104.6 + dx, 99.4 + dy)], ox, oy, deg)) + "Z"
        boca_svg = (
            f'<path d="{p_cubic(yawn_cav, ox, oy, deg)}" fill="{OREJA_SOMBRA}"/>'
            f'<path d="{p_cubic(yawn_tongue, ox, oy, deg)}" fill="{NARIZ}"/>'
            f'<path d="{f_l}{f_r}" fill="{CREMA}"/>'
        )
    else:
        boca_svg = ""

    # Bigotes suaves curvos (2 por lado)
    whiskers = (
        f'<path d="'
        f'{p_quad(((72 + dx, 98 + dy), [((56 + dx, 95 + dy), (44 + dx, 95 + dy))]), ox, oy, deg)}'
        f'{p_quad(((73 + dx, 102.5 + dy), [((57 + dx, 104 + dy), (46 + dx, 107.5 + dy))]), ox, oy, deg)}'
        f'{p_quad(((128 + dx, 98 + dy), [((144 + dx, 95 + dy), (156 + dx, 95 + dy))]), ox, oy, deg)}'
        f'{p_quad(((127 + dx, 102.5 + dy), [((143 + dx, 104 + dy), (154 + dx, 107.5 + dy))]), ox, oy, deg)}'
        f'" fill="none" stroke="{BIGOTE}" stroke-width="1.25" stroke-linecap="round"/>'
    )

    gafas_svg = ""
    if glasses:
        c_l = ellipse_path(ex_l, ey_l, 15.0, 15.0, deg, ox, oy)
        c_r = ellipse_path(ex_r, ey_r, 15.0, 15.0, deg, ox, oy)
        puente = p_quad(((93.5 + dx, ey_l - 1), [((100 + dx, ey_l - 5), (106.5 + dx, ey_l - 1))]), ox, oy, deg)
        pat_l = p_line((63.5 + dx, ey_l - 3), (56 + dx, ey_l - 6), ox, oy, deg)
        pat_r = p_line((136.5 + dx, ey_r - 3), (144 + dx, ey_r - 6), ox, oy, deg)
        gafas_svg = (
            f'<g id="gafas">'
            # Filo oscuro para despegar sobre fondo crema claro
            f'<path d="{c_l}{c_r}" fill="none" stroke="{PELO}" stroke-width="4.2" stroke-linecap="round"/>'
            f'<path d="{puente}{pat_l}{pat_r}" fill="none" stroke="{PELO}" stroke-width="4.2" stroke-linecap="round"/>'
            f'<path d="{c_l}{c_r}" fill="none" stroke="{CREMA}" stroke-width="2.4" stroke-linecap="round"/>'
            f'<path d="{puente}{pat_l}{pat_r}" fill="none" stroke="{CREMA}" stroke-width="2.4" stroke-linecap="round"/>'
            f'</g>'
        )

    luz_frente = (
        f'<path d="{p_quad(((84 + dx, 55 + dy), [((100 + dx, 52 + dy), (116 + dx, 55 + dy))]), ox, oy, deg)}" '
        f'fill="none" stroke="{LUZ}" stroke-width="1.8" stroke-linecap="round"/>'
    )

    cabeza = (
        f'<g id="cabeza">{oreja_izq}{oreja_der}'
        f'<path d="{p_cubic(h_shape, ox, oy, deg)}" fill="{PELO}"/>'
        f'{luz_frente}{ojos_abiertos}{ojos_cerrados}{nariz_svg}{boca_svg}{whiskers}{gafas_svg}</g>'
    )
    return contorno, cabeza


def collar_std(dy=0, bell=True):
    s = f'<g id="collar"><path d="M77 {110 + dy}Q100 {124 + dy} 123 {110 + dy}L124 {115 + dy}Q100 {129 + dy} 76 {115 + dy}Z" fill="#COLLAR"/>'
    if bell:
        cy = 127 + dy
        s += (
            f'<path d="{circle_path(100, cy, 4.8)}" fill="{OJO}" stroke="{PELO}" stroke-width="1"/>'
            f'<path d="M97.4 {cy + 0.5}L102.6 {cy + 0.5}" stroke="{CASCABEL_RANURA}" stroke-width="1.2" stroke-linecap="round"/>'
            f'<path d="{circle_path(98.5, cy - 1.5, 1.1)}" fill="#FFF6CC"/>'
        )
    return s + '</g>'


def cuerpo_base(dy=0):
    muslo_l = (
        (70, 160),
        [((60, 169), (57, 187), (58, 200)), ((59, 207), (62, 211), (67, 211)), ((74, 211), (75, 211), (75, 211)), ((74, 194), (74, 176), (70, 160))],
    )
    muslo_r = (
        (130, 160),
        [((140, 169), (143, 187), (142, 200)), ((141, 207), (138, 211), (133, 211)), ((126, 211), (125, 211), (125, 211)), ((126, 194), (126, 176), (130, 160))],
    )
    pecho = "M87 132Q100 140 113 132Q109 148 100 150Q91 148 87 132Z"
    return (
        f'<path d="{p_cubic(TORSO_SHAPE, close=True)}" fill="{PELO}"/>'
        f'<path d="{p_cubic(muslo_l, close=True)}" fill="{LUZ}"/>'
        f'<path d="{p_cubic(muslo_r, close=True)}" fill="{LUZ}"/>'
        f'<path d="{pecho}" fill="{LUZ}"/>'
    )


def cuerpo_espalda():
    # Lomo liso y redondeado visto de espaldas: sin mancha de pecho ni cortes verticales de patas delanteras.
    return (
        f'<path d="{p_cubic(TORSO_ESPALDA, close=True)}" fill="{PELO}"/>'
        f'<path d="M84 125Q100 128 116 125" fill="none" stroke="{LUZ}" stroke-width="2" stroke-linecap="round"/>'
        f'<path d="M65 156C59 173 58 191 61 204M135 156C141 173 142 191 139 204" fill="none" stroke="{LUZ}" stroke-width="2.4" stroke-linecap="round"/>'
    )


def cuerpo_sentado_alzado(con_pecho=False):
    muslo_l = "M68 162C59 172 57 189 59 202C60 208 64 211 71 211L80 211C83 211 84 208 82 204C76 195 72 179 68 162Z"
    muslo_r = "M132 162C141 172 143 189 141 202C140 208 136 211 129 211L120 211C117 211 116 208 118 204C124 195 128 179 132 162Z"
    patitas_traseras = (
        f'<path d="M62 205C62 201 68 199 75 200C81 201 85 205 85 210C85 213 83 214 79 214L66 214C63 214 62 211 62 205Z" fill="{PELO}" stroke="{LUZ}" stroke-width="1.4"/>'
        f'<path d="M69 214L69 209.5M75 214L75 209.5" fill="none" stroke="{LUZ_PATA}" stroke-width="1.3" stroke-linecap="round"/>'
        f'<path d="M138 205C138 201 132 199 125 200C119 201 115 205 115 210C115 213 117 214 121 214L134 214C137 214 138 211 138 205Z" fill="{PELO}" stroke="{LUZ}" stroke-width="1.4"/>'
        f'<path d="M125 214L125 209.5M131 214L131 209.5" fill="none" stroke="{LUZ_PATA}" stroke-width="1.3" stroke-linecap="round"/>'
    )
    pecho = f'<path d="M88 133Q100 140 112 133Q108 146 100 148Q92 146 88 133Z" fill="{LUZ}"/>' if con_pecho else ""
    return (
        f'<path d="{p_cubic(TORSO_SHAPE, close=True)}" fill="{PELO}"/>'
        f'<path d="{muslo_l}" fill="{LUZ}"/>'
        f'<path d="{muslo_r}" fill="{LUZ}"/>'
        f'{pecho}{patitas_traseras}'
    )


def patas_std():
    return (
        f'<g id="pata-izq"><path d="M83 152C82.5 172 82 192 82 206C82 211 85.5 214 90.5 214L97.5 214C99 214 100 213 100 211L100 152Z" fill="{PELO}"/>'
        f'<path d="M82.5 162C82 178 81.5 194 82 207M100 160L100 210" fill="none" stroke="{LUZ}" stroke-width="1.5" stroke-linecap="round"/>'
        f'<path d="M88 214L88 208.5M93.5 214L93.5 208.5" fill="none" stroke="{LUZ_PATA}" stroke-width="1.4" stroke-linecap="round"/></g>'
        f'<g id="pata-der"><path d="M117 152C117.5 172 118 192 118 206C118 211 114.5 214 109.5 214L102.5 214C101 214 100 213 100 211L100 152Z" fill="{PELO}"/>'
        f'<path d="M117.5 162C118 178 118.5 194 118 207" fill="none" stroke="{LUZ}" stroke-width="1.5" stroke-linecap="round"/>'
        f'<path d="M106.5 214L106.5 208.5M112 214L112 208.5" fill="none" stroke="{LUZ_PATA}" stroke-width="1.4" stroke-linecap="round"/></g>'
    )


def contorno_torso(extra_groups="", cola_d=COLA_STD, head_c="", torso_pts=TORSO_SHAPE):
    return (
        f'<g id="contorno">'
        f'<path d="{p_cubic(torso_pts, close=True)}" fill="{CONTORNO}" stroke="{CONTORNO}" stroke-width="5.5" stroke-linejoin="round"/>'
        f'<g id="contorno-cola"><path d="{cola_d}" fill="none" stroke="{CONTORNO}" stroke-width="17" stroke-linecap="round" stroke-linejoin="round"/></g>'
        f'{extra_groups}{head_c}</g>'
    )


def wrap_svg(body, vb="0 0 200 220"):
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{vb}">{body}</svg>'


def make_sentado():
    hc, head = head_bundle(mouth="smile")
    cont = contorno_torso(head_c=hc)
    cuerp = (
        f'<g id="cuerpo">'
        f'<g id="cola"><path d="{COLA_STD}" fill="none" stroke="{PELO}" stroke-width="12.5" stroke-linecap="round" stroke-linejoin="round"/></g>'
        f'{cuerpo_base()}{patas_std()}{collar_std()}{head}</g>'
    )
    return wrap_svg(cont + cuerp)


def make_leyendo():
    hc, head = head_bundle(dx=0, dy=5, eye_mode="down", gaze_dy=3.2, mouth="smile", glasses=True)
    cont = contorno_torso(head_c=hc)
    libro = (
        f'<g id="libro">'
        f'<path d="M47 190Q74 181 100 189Q126 181 153 190L155 211.5Q127 204 100 213.5Q73 204 45 211.5Z" fill="{LIBRO}" stroke="{PELO}" stroke-width="1.2" stroke-linejoin="round"/>'
        f'<path d="M51 188Q76 180 100 187L100 208.5Q76 200 49 205.5Z" fill="{CREMA}"/>'
        f'<path d="M149 188Q124 180 100 187L100 208.5Q124 200 151 205.5Z" fill="{CREMA}"/>'
        f'<path d="M104 204L104 214L107.5 211.5L111 214L111 204Z" fill="#COLLAR"/>'
        f'<path d="M60 191Q76 186 91 190M59 196.5Q76 191 91 195.5M140 191Q124 186 109 190M141 196.5Q124 191 109 195.5" fill="none" stroke="{BIGOTE}" stroke-width="1.2" stroke-linecap="round"/>'
        f'<path d="M100 187.5L100 208.5" fill="none" stroke="{LUZ}" stroke-width="1.3" stroke-linecap="round"/>'
        f'</g>'
    )
    patas_l = (
        f'<g id="pata-izq"><path d="M81 148C76 163 70 176 66 188C64 194 67 198 73 198L80 198C83.5 198 85.5 196 86.5 191C89 178 91 164 95 150Z" fill="{PELO}"/>'
        f'<path d="M72 198L72 193.5M77 198L77 193.5" fill="none" stroke="{LUZ_PATA}" stroke-width="1.3" stroke-linecap="round"/></g>'
        f'<g id="pata-der"><path d="M119 148C124 163 130 176 134 188C136 194 133 198 127 198L120 198C116.5 198 114.5 196 113.5 191C111 178 109 164 105 150Z" fill="{PELO}"/>'
        f'<path d="M123 198L123 193.5M128 198L128 193.5" fill="none" stroke="{LUZ_PATA}" stroke-width="1.3" stroke-linecap="round"/></g>'
    )
    cuerp = (
        f'<g id="cuerpo">'
        f'<g id="cola"><path d="{COLA_STD}" fill="none" stroke="{PELO}" stroke-width="12.5" stroke-linecap="round" stroke-linejoin="round"/></g>'
        f'{cuerpo_base()}{collar_std()}{libro}{patas_l}{head}</g>'
    )
    return wrap_svg(cont + cuerp)


def make_escribiendo():
    # Cabeza inclinada 6 grados mirando la hoja
    hc, head = head_bundle(dx=0, dy=4, deg=6, cx=97, cy=116, eye_mode="down", gaze_dx=2.0, gaze_dy=2.6, mouth="smile")
    pata_c = f'<g id="contorno-pata-der"><path d="M112 150C122 159 127 171 125 186" fill="none" stroke="{CONTORNO}" stroke-width="18.5" stroke-linecap="round" stroke-linejoin="round"/></g>'
    cont = contorno_torso(extra_groups=pata_c, head_c=hc)
    papel = (
        f'<path d="M48 199L127 194L133 213.5L44 214Z" fill="{CREMA}" stroke="{PELO}" stroke-width="1.5" stroke-linejoin="round"/>'
        f'<path d="M57 204L98 201.5M55 208.5L111 205.5" fill="none" stroke="{BIGOTE}" stroke-width="1.2" stroke-linecap="round"/>'
        # Pequeño tintero con etiqueta crema legible sobre oscuro y claro
        f'<path d="M35 204L45 204L47 214L33 214Z" fill="{PELO}" stroke="{CONTORNO}" stroke-width="1.2" stroke-linejoin="round"/>'
        f'<path d="M37 207L43 207L43.5 211L36.5 211Z" fill="{CREMA}"/>'
        f'<path d="M37 201L43 201L43 204L37 204Z" fill="{OJO}"/>'
    )
    pluma = (
        f'<g id="pluma">'
        f'<path d="M125 185C124 166 133 144 154 129C152 151 141 173 125 185Z" fill="{CREMA}" stroke="{PELO}" stroke-width="1.4" stroke-linejoin="round"/>'
        f'<path d="M116 204L151 133" fill="none" stroke="{BIGOTE}" stroke-width="1.3" stroke-linecap="round"/>'
        f'<path d="M118.5 194L115 207L122.5 196Z" fill="{PELO}"/>'
        f'</g>'
    )
    pata_der = (
        f'<g id="pata-der">'
        f'<path d="M121 166C125.5 173 127 180 125 186" fill="none" stroke="{LUZ}" stroke-width="15" stroke-linecap="round"/>'
        f'<path d="M112 150C122 159 127 171 125 186" fill="none" stroke="{PELO}" stroke-width="13" stroke-linecap="round"/>'
        f'</g>'
    )
    pata_izq = (
        f'<g id="pata-izq">'
        f'<path d="M81 150C78 165 75 180 74 191C73.5 196.5 77 199.5 82.5 199.5L88.5 199.5C93 199.5 95.5 196.5 95.5 191.5C96 180 96.5 165 97 150Z" fill="{PELO}"/>'
        f'<path d="M80 199.5L80 195M86 199.5L86 195" fill="none" stroke="{LUZ_PATA}" stroke-width="1.4" stroke-linecap="round"/>'
        f'</g>'
    )
    cuerp = (
        f'<g id="cuerpo">'
        f'<g id="cola"><path d="{COLA_STD}" fill="none" stroke="{PELO}" stroke-width="12.5" stroke-linecap="round" stroke-linejoin="round"/></g>'
        f'{cuerpo_base()}{papel}{pata_izq}{collar_std()}{pluma}{pata_der}{head}</g>'
    )
    return wrap_svg(cont + cuerp)


def make_viendo():
    # Mau completamente de espaldas: lomo continuo sin pecho ni patas delanteras, collar en la nuca, cola recogida y palomitas
    cola_v = "M104 207C83 212 56 211 45 198C39 189 45 180 56 184"
    hc, head = head_bundle(face_front=False)
    cont = contorno_torso(cola_d=cola_v, head_c=hc, torso_pts=TORSO_ESPALDA)
    palomitas = (
        f'<g id="palomitas">'
        f'<path d="M145 175L177 175L172 214L150 214Z" fill="{CREMA}" stroke="{PELO}" stroke-width="1.5" stroke-linejoin="round"/>'
        f'<path d="M153 175L158.5 175L158 214L154.5 214Z" fill="{LIBRO}"/>'
        f'<path d="M164.5 175L170 175L168 214L164 214Z" fill="{LIBRO}"/>'
        f'<path d="M144 176C140 168 147 161 153 165C155 157 166 156 168 163C174 159 182 167 178 176Z" fill="{CREMA}" stroke="{PELO}" stroke-width="1.5" stroke-linejoin="round"/>'
        f'<path d="{circle_path(152, 169.5, 1.8)}{circle_path(163, 165.5, 1.8)}{circle_path(171, 170.5, 1.8)}" fill="{OJO}"/>'
        f'</g>'
    )
    cuerp = (
        f'<g id="cuerpo">'
        f'{cuerpo_espalda()}'
        f'<g id="collar"><path d="M77 110.5Q100 115.5 123 110.5L123.5 115.5Q100 120.5 76.5 115.5Z" fill="#COLLAR"/></g>'
        f'{head}'
        f'<g id="cola"><path d="{cola_v}" fill="none" stroke="{LUZ_PATA}" stroke-width="14.8" stroke-linecap="round"/><path d="{cola_v}" fill="none" stroke="{PELO}" stroke-width="12" stroke-linecap="round"/></g>'
        f'</g>{palomitas}'
    )
    return wrap_svg(cont + cuerp)


def make_celebrando():
    hc, head = head_bundle(dx=1, dy=-3, deg=-4, cx=103, cy=109, eye_mode="dilated", mouth="open_happy")
    cont = contorno_torso(head_c=hc)
    bufanda = (
        f'<g id="bufanda">'
        f'<path d="M104 123L118 119L125 158L110 162Z" fill="#COLLAR" stroke="{PELO}" stroke-width="1.2" stroke-linejoin="round"/>'
        f'<path d="M107.7 147.6L122.3 143.2L123 147.1L108.3 151.4ZM108.8 154.4L123.6 150.2L124.3 154.1L109.4 158.2Z" fill="{CREMA}"/>'
        f'<path d="M73 107Q100 124 127 107L129 116Q100 134 71 116Z" fill="#COLLAR" stroke="{PELO}" stroke-width="1.2" stroke-linejoin="round"/>'
        f'</g>'
    )
    chispas = (
        f'<path d="M158 58L160 52L162 58L168 60L162 62L160 68L158 62L152 60Z" fill="{OJO}"/>'
        f'<path d="M41 64L42.5 60L44 64L48 65.5L44 67L42.5 71L41 67L37 65.5Z" fill="{OJO}"/>'
        f'<path d="M159 87Q165 92 160 98M164 82Q172 91 165 103" fill="none" stroke="{BIGOTE}" stroke-width="1.5" stroke-linecap="round"/>'
    )
    cuerp = (
        f'<g id="cuerpo">'
        f'<g id="cola"><path d="{COLA_STD}" fill="none" stroke="{PELO}" stroke-width="12.5" stroke-linecap="round" stroke-linejoin="round"/></g>'
        f'{cuerpo_base()}{patas_std()}{bufanda}{head}{chispas}</g>'
    )
    return wrap_svg(cont + cuerp)


def make_tapandose():
    # Orejitas bajas y ambas patitas curvándose desde los hombros para tapar los ojos sin cortar el collar
    cola_t = "M146 196C166 193 176 175 170 156C167 146 168 136 177 132"
    hc, head = head_bundle(dx=0, dy=2, eye_mode="closed_only", mouth="purr", bashful_ears=True)
    pata_l_d = "M73 134C60 124 55 104 60 83C63 72 75 69 86 73C94 76 96 84 91 91C85 97 80 106 82 130Z"
    pata_r_d = "M127 134C140 124 145 104 140 83C137 72 125 69 114 73C106 76 104 84 109 91C115 97 120 106 118 130Z"
    extra_c = (
        f'<path d="{pata_l_d}" fill="{CONTORNO}" stroke="{CONTORNO}" stroke-width="4.5" stroke-linejoin="round"/>'
        f'<path d="{pata_r_d}" fill="{CONTORNO}" stroke="{CONTORNO}" stroke-width="4.5" stroke-linejoin="round"/>'
    )
    cont = contorno_torso(extra_groups=extra_c, cola_d=cola_t, head_c=hc)
    patas_arriba = (
        f'<g id="pata-izq">'
        f'<path d="{pata_l_d}" fill="{PELO}" stroke="{LUZ_PATA}" stroke-width="1.7" stroke-linejoin="round"/>'
        f'<path d="M86 74L83 80M91 78L87 83" fill="none" stroke="{LUZ_PATA}" stroke-width="1.3" stroke-linecap="round"/>'
        f'</g>'
        f'<g id="pata-der">'
        f'<path d="{pata_r_d}" fill="{PELO}" stroke="{LUZ_PATA}" stroke-width="1.7" stroke-linejoin="round"/>'
        f'<path d="M114 74L117 80M109 78L113 83" fill="none" stroke="{LUZ_PATA}" stroke-width="1.3" stroke-linecap="round"/>'
        f'</g>'
    )
    cuerp = (
        f'<g id="cuerpo">'
        f'<g id="cola"><path d="{cola_t}" fill="none" stroke="{PELO}" stroke-width="12.5" stroke-linecap="round" stroke-linejoin="round"/></g>'
        f'{cuerpo_sentado_alzado(con_pecho=False)}{collar_std(dy=1)}{head}{patas_arriba}</g>'
    )
    return wrap_svg(cont + cuerp)


def make_durmiendo():
    # Ovillo dormido placido apoyado en y=214
    body_d = "M44 214C36 198 42 174 64 162C88 148 130 148 152 160C170 170 174 198 164 214Z"
    muslo = "M136 162C155 168 167 184 163 202C162 208 159 212 155 214L144 214C151 198 149 180 136 162Z"
    cola_d = "M163 205C150 214 118 215.5 92 213.5"
    deg = -14
    ox, oy = 83.5, 180.0
    h_shape = shift_pts(HEAD_SHAPE, -24, 96)
    e_l_out = shift_pts(EAR_L_OUT, -24, 96)
    e_l_in = shift_pts(EAR_L_IN, -24, 96)
    e_r_out = shift_pts(EAR_R_OUT, -24, 96)
    e_r_in = shift_pts(EAR_R_IN, -24, 96)

    cont = (
        f'<g id="contorno">'
        f'<path d="{body_d}" fill="{CONTORNO}" stroke="{CONTORNO}" stroke-width="5.5" stroke-linejoin="round"/>'
        f'<g id="contorno-cabeza">'
        f'<path d="{p_cubic(h_shape, ox, oy, deg)}" fill="{CONTORNO}" stroke="{CONTORNO}" stroke-width="5.5" stroke-linejoin="round"/>'
        f'<g id="contorno-oreja-izq"><path d="{p_cubic(e_l_out, ox, oy, deg)}" fill="{CONTORNO}" stroke="{CONTORNO}" stroke-width="6.5" stroke-linejoin="round"/></g>'
        f'<g id="contorno-oreja-der"><path d="{p_cubic(e_r_out, ox, oy, deg)}" fill="{CONTORNO}" stroke="{CONTORNO}" stroke-width="6.5" stroke-linejoin="round"/></g>'
        f'</g>'
        f'<g id="contorno-cola"><path d="{cola_d}" fill="none" stroke="{CONTORNO}" stroke-width="16" stroke-linecap="round"/></g>'
        f'</g>'
    )

    cl_l = p_quad(((67.5 - 24, 81 + 96), [((78.5 - 24, 89 + 96), (89.5 - 24, 81 + 96))]), ox, oy, deg)
    cl_r = p_quad(((110.5 - 24, 81 + 96), [((121.5 - 24, 89 + 96), (132.5 - 24, 81 + 96))]), ox, oy, deg)
    nariz_p = (
        (100 - 24, 99.5 + 96),
        [
            ((97.4 - 24, 99.3 + 96), (95.8 - 24, 96.5 + 96), (96.4 - 24, 95.3 + 96)),
            ((97.2 - 24, 94.3 + 96), (102.8 - 24, 94.3 + 96), (103.6 - 24, 95.3 + 96)),
            ((104.2 - 24, 96.5 + 96), (102.6 - 24, 99.3 + 96), (100 - 24, 99.5 + 96)),
        ],
    )
    boca_d = p_quad(((93.5 - 24, 102 + 96), [((96.8 - 24, 105.5 + 96), (100 - 24, 102.5 + 96)), ((103.2 - 24, 105.5 + 96), (106.5 - 24, 102 + 96))]), ox, oy, deg)
    bigotes_d = (
        f'{p_quad(((72 - 24, 98 + 96), [((56 - 24, 95 + 96), (45 - 24, 95 + 96))]), ox, oy, deg)}'
        f'{p_quad(((73 - 24, 102 + 96), [((57 - 24, 104 + 96), (47 - 24, 107 + 96))]), ox, oy, deg)}'
        f'{p_quad(((128 - 24, 98 + 96), [((144 - 24, 95 + 96), (155 - 24, 95 + 96))]), ox, oy, deg)}'
        f'{p_quad(((127 - 24, 102 + 96), [((143 - 24, 104 + 96), (153 - 24, 107 + 96))]), ox, oy, deg)}'
    )

    head_d = (
        f'<g id="cabeza">'
        f'<g id="oreja-izq"><path d="{p_cubic(e_l_out, ox, oy, deg)}" fill="{PELO}" stroke="{PELO}" stroke-width="3" stroke-linejoin="round"/><path d="{p_cubic(e_l_in, ox, oy, deg)}" fill="{OREJA_INT}"/></g>'
        f'<g id="oreja-der"><path d="{p_cubic(e_r_out, ox, oy, deg)}" fill="{PELO}" stroke="{PELO}" stroke-width="3" stroke-linejoin="round"/><path d="{p_cubic(e_r_in, ox, oy, deg)}" fill="{OREJA_INT}"/></g>'
        f'<path d="{p_cubic(h_shape, ox, oy, deg)}" fill="{PELO}"/>'
        f'<g id="ojos-abiertos" opacity="0"><path d="{circle_path(55, 180, 9)}" fill="{OJO}"/></g>'
        f'<g id="ojos-cerrados"><path d="{cl_l}{cl_r}" fill="none" stroke="{OJO}" stroke-width="3" stroke-linecap="round"/></g>'
        f'<path d="{p_cubic(nariz_p, ox, oy, deg)}" fill="{NARIZ}"/>'
        f'<path d="{boca_d}" fill="none" stroke="{BOCA}" stroke-width="1.4" stroke-linecap="round"/>'
        f'<path d="{bigotes_d}" fill="none" stroke="{BIGOTE}" stroke-width="1.2" stroke-linecap="round"/>'
        f'</g>'
    )

    cuerp = (
        f'<g id="cuerpo">'
        f'<path d="{body_d}" fill="{PELO}"/>'
        f'<path d="{muslo}" fill="{LUZ}"/>'
        f'<g id="collar"><path d="M117 151Q128 176 120 203L125.5 204Q134 176 122.5 150Z" fill="#COLLAR"/></g>'
        f'{head_d}'
        f'<g id="cola"><path d="{cola_d}" fill="none" stroke="{LUZ}" stroke-width="13" stroke-linecap="round"/><path d="{cola_d}" fill="none" stroke="{PELO}" stroke-width="10.5" stroke-linecap="round"/></g>'
        f'</g>'
    )
    return wrap_svg(cont + cuerp)


def make_jugando():
    # Agazapado jugueton mirando al ovillo (170, 197), zarpa derecha levantada (114, 168)
    cola_j = "M64 198C38 196 27 172 35 150C40 135 32 122 23 120"
    torso_j = (
        (70, 138),
        [((56, 150), (45, 172), (45, 196)), ((45, 208), (51, 214), (61, 214)), ((100, 214), (139, 214), (139, 214)), ((149, 214), (155, 208), (155, 196)), ((155, 172), (144, 150), (130, 138))],
    )
    hc, head = head_bundle(dx=0, dy=40, deg=8, cx=96, cy=152, eye_mode="dilated", gaze_dx=2.6, gaze_dy=2.2, mouth="purr")
    pata_c = f'<g id="contorno-pata-der"><path d="M114 168C130 166 147 170 159 181" fill="none" stroke="{CONTORNO}" stroke-width="18.5" stroke-linecap="round"/></g>'
    cont = (
        f'<g id="contorno">'
        f'<path d="{p_cubic(torso_j)}" fill="{CONTORNO}" stroke="{CONTORNO}" stroke-width="5.5" stroke-linejoin="round"/>'
        f'<g id="contorno-cola"><path d="{cola_j}" fill="none" stroke="{CONTORNO}" stroke-width="17" stroke-linecap="round"/></g>'
        f'{hc}{pata_c}</g>'
    )
    ovillo = (
        f'<g id="ovillo">'
        f'<path d="M156 208C130 214 102 214 80 212.5C70 211.5 66 207 70 203.5" fill="none" stroke="{LIBRO}" stroke-width="1.6" stroke-linecap="round"/>'
        f'<path d="{circle_path(170, 197, 17)}" fill="{LIBRO}" stroke="{PELO}" stroke-width="1.3"/>'
        f'<path d="M155 190.8Q170 200.8 185 189.5M153.8 200.8Q170 210.8 186.2 199.5M163.8 180.8Q171.2 195.8 162.5 212M175 180.8Q181.2 194.5 173.8 213.2" fill="none" stroke="{CREMA}" stroke-width="1.4" stroke-linecap="round"/>'
        f'</g>'
    )
    pata_der = (
        f'<g id="pata-der">'
        f'<path d="M138 168C146 170 154 175 159 181" fill="none" stroke="{LUZ}" stroke-width="15" stroke-linecap="round"/>'
        f'<path d="M114 168C130 166 147 170 159 181" fill="none" stroke="{PELO}" stroke-width="13" stroke-linecap="round"/>'
        f'</g>'
    )
    pata_izq = (
        f'<g id="pata-izq"><path d="M77 162C77 182 77 196 77 206C77 211 80 214 85 214L95 214C98 214 99 212 99 209L98 162Z" fill="{PELO}"/><path d="M88 198L88 208" fill="none" stroke="{LUZ}" stroke-width="1.4" stroke-linecap="round"/></g>'
    )
    cuerp = (
        f'<g id="cuerpo">'
        f'<g id="cola"><path d="{cola_j}" fill="none" stroke="{PELO}" stroke-width="12.5" stroke-linecap="round"/></g>'
        f'<path d="{p_cubic(torso_j)}" fill="{PELO}"/>'
        f'<path d="M52 170C46 182 46 200 52 208C54 211 57 212.5 61 212.5L70 212.5C68 196 63 182 52 170Z" fill="{LUZ}"/>'
        f'<path d="M148 170C154 182 154 200 148 208C146 211 143 212.5 139 212.5L130 212.5C132 196 137 182 148 170Z" fill="{LUZ}"/>'
        f'{pata_izq}{collar_std(dy=41)}{head}{ovillo}{pata_der}</g>'
    )
    return wrap_svg(cont + cuerp)


def make_ronroneando():
    hc, head = head_bundle(dx=0, dy=0, deg=8, cx=97, cy=113, eye_mode="relaxed", mouth="purr")
    cont = contorno_torso(head_c=hc)
    # Onda suavecita de ronroneo a la izquierda
    ronroneo = f'<path d="M40 72Q35 79 40 86M34 67Q27 79 34 91" fill="none" stroke="{BIGOTE}" stroke-width="1.4" stroke-linecap="round"/>'
    cuerp = (
        f'<g id="cuerpo">'
        f'<g id="cola"><path d="{COLA_STD}" fill="none" stroke="{PELO}" stroke-width="12.5" stroke-linecap="round" stroke-linejoin="round"/></g>'
        f'{cuerpo_base()}{patas_std()}{collar_std()}{head}{ronroneo}</g>'
    )
    return wrap_svg(cont + cuerp)


def make_bostezando():
    # Boquita ovalada integrada dentro del hocico (sin bulto deforme en la barbilla)
    hc, head = head_bundle(dx=0, dy=-2, deg=-7, cx=104, cy=108, eye_mode="squint_happy", mouth="yawn")
    cont = contorno_torso(head_c=hc)
    cuerp = (
        f'<g id="cuerpo">'
        f'<g id="cola"><path d="{COLA_STD}" fill="none" stroke="{PELO}" stroke-width="12.5" stroke-linecap="round" stroke-linejoin="round"/></g>'
        f'{cuerpo_base()}{patas_std()}{collar_std()}{head}</g>'
    )
    return wrap_svg(cont + cuerp)


def make_fotografiando():
    # Nueva postura nº 12 para Altair: Mau sujetando con orgullo su cámara analógica retro
    hc, head = head_bundle(dx=0, dy=-1, deg=-4, cx=100, cy=112, eye_mode="dilated", mouth="smile")
    cont = contorno_torso(head_c=hc)
    correa = f'<path d="M84 114L85 152M116 114L115 152" fill="none" stroke="#COLLAR" stroke-width="3" stroke-linecap="round"/>'
    camara = (
        f'<g id="camara">'
        # Cuerpo principal de cámara retro
        f'<path d="M74 156L126 156L126 192L74 192Z" fill="{PELO}" stroke="{CREMA}" stroke-width="1.6" stroke-linejoin="round"/>'
        # Placa superior crema
        f'<path d="M74 156L126 156L126 165L74 165Z" fill="{CREMA}" stroke="{PELO}" stroke-width="1.3" stroke-linejoin="round"/>'
        # Visor, zapata y disparador dorado
        f'<path d="M92 150L108 150L109 156L91 156Z" fill="{CREMA}" stroke="{PELO}" stroke-width="1.3" stroke-linejoin="round"/>'
        f'<path d="M81 152L86 152L86 156L81 156Z" fill="{OJO}" stroke="{PELO}" stroke-width="1"/>'
        f'<path d="M112 158L121 158L121 163L112 163Z" fill="{PELO}"/>'
        # Objetivo central con anillo dorado y reflejo turquesa
        f'<path d="{circle_path(100, 176, 12)}" fill="{CREMA}" stroke="{PELO}" stroke-width="1.4"/>'
        f'<path d="{circle_path(100, 176, 9.2)}" fill="{PELO}" stroke="{OJO}" stroke-width="1.6"/>'
        f'<path d="{circle_path(100, 176, 5.8)}" fill="{LUZ}"/>'
        f'<path d="{circle_path(102.2, 173.8, 2.0)}" fill="{LENTE_BRILLO}"/>'
        f'<path d="{circle_path(97.5, 178.5, 1.0)}" fill="{BRILLO}"/>'
        f'</g>'
    )
    patas_cam = (
        f'<g id="pata-izq"><path d="M77 148C70 158 67 170 71 180C73 184 79 183 81 178C83 172 84 162 87 152Z" fill="{PELO}" stroke="{LUZ_PATA}" stroke-width="1.5" stroke-linejoin="round"/>'
        f'<path d="M76 171L80.5 171M75.5 176L80 176" fill="none" stroke="{LUZ_PATA}" stroke-width="1.3" stroke-linecap="round"/></g>'
        f'<g id="pata-der"><path d="M123 148C130 158 133 170 129 180C127 184 121 183 119 178C117 172 116 162 113 152Z" fill="{PELO}" stroke="{LUZ_PATA}" stroke-width="1.5" stroke-linejoin="round"/>'
        f'<path d="M124 171L119.5 171M124.5 176L120 176" fill="none" stroke="{LUZ_PATA}" stroke-width="1.3" stroke-linecap="round"/></g>'
    )
    cuerp = (
        f'<g id="cuerpo">'
        f'<g id="cola"><path d="{COLA_STD}" fill="none" stroke="{PELO}" stroke-width="12.5" stroke-linecap="round" stroke-linejoin="round"/></g>'
        f'{cuerpo_sentado_alzado(con_pecho=False)}{collar_std(bell=False)}{correa}{camara}{patas_cam}{head}</g>'
    )
    return wrap_svg(cont + cuerp)


def make_escondido():
    # +8 en Y respecto a sentado para encajar exactamente con BAJADA_ESCONDER = 142f
    h_shape = shift_pts(HEAD_SHAPE, 0, 8)
    e_l_out = shift_pts(EAR_L_OUT, 0, 8)
    e_l_in = shift_pts(EAR_L_IN, 0, 8)
    e_r_out = shift_pts(EAR_R_OUT, 0, 8)
    e_r_in = shift_pts(EAR_R_IN, 0, 8)

    cont = (
        f'<g id="contorno"><g id="contorno-cabeza">'
        f'<path d="{p_cubic(h_shape)}" fill="{CONTORNO}" stroke="{CONTORNO}" stroke-width="5.5" stroke-linejoin="round"/>'
        f'<g id="contorno-oreja-izq"><path d="{p_cubic(e_l_out)}" fill="{CONTORNO}" stroke="{CONTORNO}" stroke-width="6.5" stroke-linejoin="round"/></g>'
        f'<g id="contorno-oreja-der"><path d="{p_cubic(e_r_out)}" fill="{CONTORNO}" stroke="{CONTORNO}" stroke-width="6.5" stroke-linejoin="round"/></g>'
        f'</g></g>'
    )
    cabeza = (
        f'<g id="cabeza">'
        f'<g id="oreja-izq"><path d="{p_cubic(e_l_out)}" fill="{PELO}" stroke="{PELO}" stroke-width="3" stroke-linejoin="round"/><path d="{p_cubic(e_l_in)}" fill="{OREJA_INT}"/></g>'
        f'<g id="oreja-der"><path d="{p_cubic(e_r_out)}" fill="{PELO}" stroke="{PELO}" stroke-width="3" stroke-linejoin="round"/><path d="{p_cubic(e_r_in)}" fill="{OREJA_INT}"/></g>'
        f'<path d="{p_cubic(h_shape)}" fill="{PELO}"/>'
        f'</g>'
    )
    return wrap_svg(cont + cabeza, vb="0 0 200 80")


POSES = {
    "sentado": make_sentado,
    "leyendo": make_leyendo,
    "escribiendo": make_escribiendo,
    "viendo": make_viendo,
    "celebrando": make_celebrando,
    "tapandose": make_tapandose,
    "durmiendo": make_durmiendo,
    "jugando": make_jugando,
    "ronroneando": make_ronroneando,
    "bostezando": make_bostezando,
    "fotografiando": make_fotografiando,
    "escondido": make_escondido,
}


def main():
    os.makedirs(SVG_DIR, exist_ok=True)
    for nombre, fn in POSES.items():
        ruta = os.path.join(SVG_DIR, f"mau-{nombre}.svg")
        with open(ruta, "w", encoding="utf-8") as f:
            f.write(fn())
        print("escrito", ruta)


if __name__ == "__main__":
    main()
