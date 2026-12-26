#!/usr/bin/env python3
"""Connected textures for the multiblock blocks of Mekanism: Generators (turbine, fission reactor, fusion reactor, reactor glass, coil, condenser).

Same scheme as tools/convert-ctm.py of the base project (Mekanism Fabric port), which replaces the Connected Textures Mod upstream relies on; see that script and
io.github.joelyeen.mekanismfabric.ctm.CtmConnections for the full description. In short: the blocks of a connection group carry six boolean block state
properties ctm_down .. ctm_east (added by the base's BlockStateHelper as soon as the group is registered through CtmConnections.registerAddonGroups, see
io.github.joelyeen.mekanismgenerators.GeneratorsCtm), this script rewrites the blockstates to select a per-mask fallback model from them and writes

  assets/mekanismgenerators/models/block/ctm/<model>_m<mask>.json   (64 fallback / item / particle models per original model, wiped on each run)
  assets/mekanismgenerators/blockstates/<block>.json                (variants for every ctm_* combination)
  assets/mekanismgenerators/ctm_specs.json                          (read by the base's ctm.client.CtmClient for the namespace mekanismgenerators: per block variant
                                                                      the layers of per face texture descriptors, the face view geometry and the 256 entry mask -> tile table;
                                                                      same format as assets/mekanism/ctm_specs.json)

Input (upstream, copied by tools/sync-generators.sh): textures/block/<name>.png.mcmeta with the `ctm` section (type CTM = 2x2 compact sheet textures/ctm/<name>.png,
32x32; connect_to = block ids of the connection group; an absent connect_to means "only connects to itself"), plus the original blockstates / models.
The connection groups computed from the connect_to lists are checked against the GROUPS table below (mirrored by io.github.joelyeen.mekanismgenerators.GeneratorsCtm);
the script fails if they differ, so a new upstream CTM block cannot be forgotten.

Idempotent: the blockstates are rewritten from BLOCKS (a blockstate that already uses ctm_* variants is regenerated from the model names below, not from itself).
Needs the base mod's assets/mekanism next to assets/mekanismgenerators (models inherit from mekanism:block/machine); sync-generators.sh builds such a scratch tree.
Usage: convert-ctm.py <assets/mekanismgenerators dir>
"""
import json, pathlib, shutil, sys

root = pathlib.Path(sys.argv[1])
NS = "mekanismgenerators"
BASE_NS = "mekanism"
base_root = root.parent / BASE_NS
models = root / "models" / "block"
textures = root / "textures"

DIRS = ["down", "up", "north", "south", "west", "east"]  # Direction.get3DDataValue() order, mirrored by CtmConnections.PROPERTIES
PROP = {d: "ctm_" + d for d in DIRS}

# (blockstate name) -> list of (state properties, model path below models/block). The state properties are the upstream blockstate variant keys.
BLOCKS = {
    "turbine_casing": [({}, "turbine/casing")],
    "turbine_valve": [({}, "turbine/valve")],
    "turbine_vent": [({}, "turbine/vent")],
    "electromagnetic_coil": [({}, "electromagnetic_coil")],
    "saturating_condenser": [({}, "saturating_condenser")],
    "fission_reactor_casing": [({}, "fission/casing")],
    "fission_reactor_logic_adapter": [({}, "fission/logic_adapter")],
    "fission_reactor_port": [({"mode": "input"}, "fission/port_input"), ({"mode": "output_coolant"}, "fission/port_output_coolant"),
                             ({"mode": "output_waste"}, "fission/port_output_waste")],
    "fusion_reactor_frame": [({}, "fusion/frame")],
    "fusion_reactor_controller": [({"active": "false"}, "fusion/controller"), ({"active": "true"}, "fusion/controller_on")],
    "fusion_reactor_logic_adapter": [({}, "fusion/logic_adapter")],
    "fusion_reactor_port": [({"active": "false"}, "fusion/port"), ({"active": "true"}, "fusion/port_output")],
    "laser_focus_matrix": [({}, "fusion/laser_focus_matrix")],
    "reactor_glass": [({}, "reactor_glass")],
}

# Connection groups (block names), must equal the groups derived from the mcmeta connect_to lists; mirrored by GeneratorsCtm.java (BlockType based there).
GROUPS = [
    ["turbine_casing", "turbine_valve", "turbine_vent"],
    ["fission_reactor_casing", "fission_reactor_port", "fission_reactor_logic_adapter"],
    ["fusion_reactor_frame", "fusion_reactor_controller", "fusion_reactor_logic_adapter", "fusion_reactor_port"],
    ["reactor_glass", "laser_focus_matrix"],
    ["electromagnetic_coil"],
    ["saturating_condenser"],
]

# 47 tile ("optifine_full", 12x4 tiles of 16px) lookup, key = (top, right, bottom, left, notch top-left, notch top-right, notch bottom-right, notch bottom-left) where
# the edge flags say if the neighbour at that edge of the face is connected and a notch flag is set when both adjacent edges are connected but the diagonal neighbour in
# between is not (the sheet then shows the little inside corner mark). Derived from the pixels of textures/ctm/thermal_evaporation_block*_full.png (border line next
# to a not connected edge, dark L shaped mark at the corner of a notch). NOTE: tiles 4/5/16/17 are the *notched* variants of the bottom-right / bottom-left / top-right /
# top-left outer corners (mark at the corner), the plain outer corner tiles are 13/15/37/39; the boiler casing sheet draws no mark in either so it looks the same there.
# Tile 47 duplicates 26 and is unused.
FULL47 = {
    (0,0,0,0,0,0,0,0): 0,
    (0,0,0,1,0,0,0,0): 3,
    (0,0,1,0,0,0,0,0): 12,
    (0,0,1,1,0,0,0,0): 15,
    (0,0,1,1,0,0,0,1): 5,
    (0,1,0,0,0,0,0,0): 1,
    (0,1,0,1,0,0,0,0): 2,
    (0,1,1,0,0,0,0,0): 13,
    (0,1,1,0,0,0,1,0): 4,
    (0,1,1,1,0,0,0,0): 14,
    (0,1,1,1,0,0,0,1): 31,
    (0,1,1,1,0,0,1,0): 29,
    (0,1,1,1,0,0,1,1): 7,
    (1,0,0,0,0,0,0,0): 36,
    (1,0,0,1,0,0,0,0): 39,
    (1,0,0,1,1,0,0,0): 17,
    (1,0,1,0,0,0,0,0): 24,
    (1,0,1,1,0,0,0,0): 27,
    (1,0,1,1,0,0,0,1): 41,
    (1,0,1,1,1,0,0,0): 43,
    (1,0,1,1,1,0,0,1): 19,
    (1,1,0,0,0,0,0,0): 37,
    (1,1,0,0,0,1,0,0): 16,
    (1,1,0,1,0,0,0,0): 38,
    (1,1,0,1,0,1,0,0): 42,
    (1,1,0,1,1,0,0,0): 40,
    (1,1,0,1,1,1,0,0): 18,
    (1,1,1,0,0,0,0,0): 25,
    (1,1,1,0,0,0,1,0): 30,
    (1,1,1,0,0,1,0,0): 28,
    (1,1,1,0,0,1,1,0): 6,
    (1,1,1,1,0,0,0,0): 26,
    (1,1,1,1,0,0,0,1): 33,
    (1,1,1,1,0,0,1,0): 32,
    (1,1,1,1,0,0,1,1): 11,
    (1,1,1,1,0,1,0,0): 44,
    (1,1,1,1,0,1,0,1): 35,
    (1,1,1,1,0,1,1,0): 10,
    (1,1,1,1,0,1,1,1): 20,
    (1,1,1,1,1,0,0,0): 45,
    (1,1,1,1,1,0,0,1): 23,
    (1,1,1,1,1,0,1,0): 34,
    (1,1,1,1,1,0,1,1): 8,
    (1,1,1,1,1,1,0,0): 22,
    (1,1,1,1,1,1,0,1): 9,
    (1,1,1,1,1,1,1,0): 21,
    (1,1,1,1,1,1,1,1): 46,
}
assert len(FULL47) == 47 and len(set(FULL47.values())) == 47


def full_tile(t, r, b, l, dtl=1, dtr=1, dbr=1, dbl=1):
    """Tile index for the connection flags of the four edges and the four diagonals (a diagonal only matters when both adjacent edges are connected)."""
    return FULL47[(t, r, b, l, int(t and l and not dtl), int(t and r and not dtr), int(b and r and not dbr), int(b and l and not dbl))]


# view (u right, v down) coordinates in 0..16 of a face -> block coordinates; matches the default uv of vanilla model faces
W = {
    "north": lambda u, v: (16 - u, 16 - v, 0),
    "south": lambda u, v: (u, 16 - v, 16),
    "west": lambda u, v: (0, 16 - v, u),
    "east": lambda u, v: (16, 16 - v, 16 - u),
    "up": lambda u, v: (u, 16, v),
    "down": lambda u, v: (u, 0, 16 - v),
}
VEC = {(1, 0, 0): "east", (-1, 0, 0): "west", (0, 1, 0): "up", (0, -1, 0): "down", (0, 0, 1): "south", (0, 0, -1): "north"}
OUT = {"north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}


def neighbour_dirs(face):
    """Directions of the neighbours at the top/right/bottom/left edge of the face as seen when looking at it."""
    o = W[face](0, 0)
    ur = tuple(a - b for a, b in zip(W[face](1, 0), o))
    vd = tuple(a - b for a, b in zip(W[face](0, 1), o))
    neg = lambda t: tuple(-x for x in t)
    return {"t": VEC[neg(vd)], "r": VEC[ur], "b": VEC[vd], "l": VEC[neg(ur)]}


EDGES = {f: neighbour_dirs(f) for f in W}


def num(x):
    x = round(x, 5)
    return int(x) if x == int(x) else x



def load(path):
    return json.loads(path.read_text(encoding="utf-8"))


def split_id(ident):
    """'ns:path' -> (ns, path); a plain path is minecraft's."""
    ns, _, path = ident.rpartition(":")
    return (ns or "minecraft", path)


def model_file(ns, path):
    """File of a model id below models/ (path starts with block/), None for vanilla models."""
    if ns == NS:
        return root / "models" / (path + ".json")
    if ns == BASE_NS:
        return base_root / "models" / (path + ".json")
    return None


def resolve_model(mid):
    """Flattens the parent chain of a model id: -> (textures, elements or None, vanilla parent path or None)."""
    ns, path = split_id(mid)
    f = model_file(ns, path)
    assert f is not None and f.exists(), "model not found: " + mid
    data = load(f)
    parent = data.get("parent")
    tex, elements, vanilla = {}, None, None
    if parent:
        pns, ppath = split_id(parent)
        if model_file(pns, ppath) is not None:
            tex, elements, vanilla = resolve_model(parent)
        else:
            vanilla = ppath
    tex = dict(tex)
    tex.update(data.get("textures", {}))
    return tex, data.get("elements", elements), vanilla


def tex_ref(tex, ref):
    seen = 0
    while ref.startswith("#"):
        ref = tex[ref[1:]]
        seen += 1
        assert seen < 20
    ns, path = split_id(ref)
    return ns + ":" + path


def layers_of(mid):
    """-> (particle texture, [(faces {dir: texture id}, light emission)])."""
    tex, elements, vanilla = resolve_model(mid)
    layers = []
    if elements:
        for el in elements:
            assert el["from"] == [0, 0, 0] and el["to"] == [16, 16, 16], (mid, el.get("name"))
            layers.append(({d: tex_ref(tex, f["texture"]) for d, f in el["faces"].items()}, el.get("light_emission", 0)))
    elif vanilla == "block/cube_all":
        layers.append(({d: tex_ref(tex, "#all") for d in DIRS}, 0))
    else:
        raise SystemExit("unsupported model " + mid + " " + str(vanilla))
    particle = tex_ref(tex, "#particle") if "particle" in tex else layers[0][0].get("north") or next(iter(layers[0][0].values()))
    return particle, layers


def ctm_meta(tid):
    """The `ctm` section of the mcmeta of a mekanismgenerators block texture id, or None."""
    ns, path = split_id(tid)
    if ns == NS and path.startswith("block/"):
        meta = textures / "block" / (path[len("block/"):] + ".png.mcmeta")
        if meta.exists():
            return load(meta).get("ctm")
    return None


def ctm_desc(tid):
    """Texture id -> ('plain', id) | ('compact', sheet, base). (The generators only have 2x2 compact sheets, no 12x4 "full" ones.)"""
    ctm = ctm_meta(tid)
    if ctm:
        assert ctm.get("type") == "CTM" and not ctm.get("proxy"), "unsupported ctm type in " + tid
        return ("compact", ctm["textures"][0], tid)
    return ("plain", tid)


class Model:
    def __init__(self, particle):
        self.tex = {"particle": particle}
        self.elements = []

    def var(self, tid):
        for k, v in self.tex.items():
            if v == tid and k != "particle":
                return "#" + k
        k = "t%d" % len(self.tex)
        self.tex[k] = tid
        return "#" + k

    def quad(self, face, u0, v0, u1, v1, tid, suv, emission=0, offset=0.0):
        a, b = W[face](u0, v0), W[face](u1, v1)
        lo = [min(x, y) for x, y in zip(a, b)]
        hi = [min(max(x, y), 16) for x, y in zip(a, b)]
        if offset:
            lo = [x + o * offset for x, o in zip(lo, OUT[face])]
            hi = [x + o * offset for x, o in zip(hi, OUT[face])]
        el = {"from": [num(x) for x in lo], "to": [num(x) for x in hi],
              "faces": {face: {"uv": [num(x) for x in suv], "texture": self.var(tid), "cullface": face}}}
        if emission:
            el["light_emission"] = emission
        self.elements.append(el)

    def face(self, face, desc, mask, emission=0, offset=0.0):
        conn = {e: bool(mask >> DIRS.index(d) & 1) for e, d in EDGES[face].items()}
        kind = desc[0]
        if kind == "plain":
            self.quad(face, 0, 0, 16, 16, desc[1], (0, 0, 16, 16), emission, offset)
        elif kind == "full":
            #Diagonals are unknown here (fallback models): assume them connected, so only plain outer corners and edges are used
            idx = full_tile(int(conn["t"]), int(conn["r"]), int(conn["b"]), int(conn["l"]))
            col, row = idx % 12, idx // 12
            self.quad(face, 0, 0, 16, 16, desc[1], (col * 16 / 12, row * 4, (col + 1) * 16 / 12, (row + 1) * 4), emission, offset)
        else:
            sheet, base = desc[1], desc[2]
            #Source of each corner quarter: (texture, tile column, tile row); tile None = the unconnected base texture
            src = {}
            for qy in (0, 1):
                for qx in (0, 1):
                    h = conn["l" if qx == 0 else "r"]
                    v = conn["t" if qy == 0 else "b"]
                    if not h and not v:
                        src[qx, qy] = (base, None)
                    else:
                        src[qx, qy] = (sheet, (0, 0) if h and v else ((1, 0) if v else (0, 1)))

            def region(x0, y0, x1, y1):
                """uv of the face region covering quarters x0..x1, y0..y1 (inclusive) that all come from the same tile."""
                tid, tile = src[x0, y0]
                if tile is None:
                    return (8 * x0, 8 * y0, 8 * x1 + 8, 8 * y1 + 8)
                return (8 * tile[0] + 4 * x0, 8 * tile[1] + 4 * y0, 8 * tile[0] + 4 * x1 + 4, 8 * tile[1] + 4 * y1 + 4)

            def emit(x0, y0, x1, y1):
                self.quad(face, 8 * x0, 8 * y0, 8 * x1 + 8, 8 * y1 + 8, src[x0, y0][0], region(x0, y0, x1, y1), emission, offset)

            if len(set(src.values())) == 1:
                emit(0, 0, 1, 1)
            else:
                for qy in (0, 1):
                    if src[0, qy] == src[1, qy]:
                        emit(0, qy, 1, qy)
                    else:
                        emit(0, qy, 0, qy)
                        emit(1, qy, 1, qy)

    def json(self):
        return {"textures": self.tex, "elements": self.elements}


def build(layers, particle, mask):
    m = Model(particle)
    for faces, emission in layers:
        for face, tid in faces.items():
            m.face(face, ctm_desc(tid), mask, emission)
    return m



def write_model(name, data):
    f = models / "ctm" / (name + ".json")
    f.parent.mkdir(parents=True, exist_ok=True)
    f.write_text(json.dumps(data, separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")


def generate(path):
    """Writes the 64 mask models of one original model (path below models/block); returns the model id function (mask -> id)."""
    particle, layers = layers_of(NS + ":block/" + path)
    for mask in range(64):
        write_model("%s_m%d" % (path, mask), build(layers, particle, mask).json())
    return lambda mask: "%s:block/ctm/%s_m%d" % (NS, path, mask)


def desc_json(desc):
    if desc[0] == "plain":
        return {"k": "plain", "tex": desc[1]}
    if desc[0] == "full":
        return {"k": "full", "sheet": desc[1]}
    return {"k": "compact", "sheet": desc[1], "base": desc[2]}


def layers_json(layers):
    """layers: [(faces {dir: texture id}, light emission, offset)] -> json layers of ctm_specs.json."""
    return [{"emission": emission, "offset": offset, "faces": {d: desc_json(ctm_desc(tid)) for d, tid in faces.items()}} for faces, emission, offset in layers]




def spec_alt(path):
    """The (only) alternative of a variant: the layers of the original model for the dynamic model."""
    _, raw = layers_of(NS + ":block/" + path)
    return {"weight": 1, "layers": layers_json([(faces, emission, 0) for faces, emission in raw])}


def views_json():
    """Geometry of the face views: block point (0..16) of a view point (u right, v down; 0..16) = o + u / 16 * u_axis + v / 16 * v_axis, and the directions of the
    neighbours at the top / right / bottom / left edge of the face as seen when looking at it."""
    out = {}
    for face, w in W.items():
        o = w(0, 0)
        out[face] = {"o": list(o), "u": [a - b for a, b in zip(w(16, 0), o)], "v": [a - b for a, b in zip(w(0, 16), o)],
                     "edges": [EDGES[face][e] for e in "trbl"]}
    return out


def mask_table():
    """256 entries: bit 0..7 = top, right, bottom, left, top-left, top-right, bottom-right, bottom-left neighbour connected -> tile of the 47 tile sheets."""
    out = []
    for m in range(256):
        t, r, b, l, dtl, dtr, dbr, dbl = [m >> i & 1 for i in range(8)]
        out.append(full_tile(t, r, b, l, dtl, dtr, dbr, dbl))
    return out


def check_groups():
    """The connect_to lists of the mcmeta files of every texture a block uses must be exactly the block's GROUPS entry (no connect_to = the block itself)."""
    group_of = {}
    for group in GROUPS:
        for block in group:
            assert block not in group_of, block
            group_of[block] = frozenset(group)
    assert set(group_of) == set(BLOCKS), "GROUPS and BLOCKS differ: %s" % sorted(set(group_of) ^ set(BLOCKS))
    used = set()
    for block, variants in BLOCKS.items():
        for _, path in variants:
            _, layers = layers_of(NS + ":block/" + path)
            for faces, _ in layers:
                for tid in set(faces.values()):
                    ctm = ctm_meta(tid)
                    if not ctm:
                        continue
                    used.add(split_id(tid)[1][len("block/"):])
                    connect = ctm.get("extra", {}).get("connect_to")
                    got = frozenset(e["block"][len(NS) + 1:] for e in connect) if connect else frozenset([block])
                    if got != group_of[block]:
                        raise SystemExit("connect_to of %s (used by %s) is %s, expected the group %s" % (tid, block, sorted(got), sorted(group_of[block])))
    every = {p.name[:-len(".png.mcmeta")] for p in (textures / "block").glob("*.png.mcmeta") if "ctm" in load(p)}
    if every != used:
        raise SystemExit("CTM textures not used by any block of BLOCKS: %s" % sorted(every - used))


def main():
    check_groups()
    shutil.rmtree(models / "ctm", ignore_errors=True)
    cache = {}
    total = 0
    specs = {}
    for block, variants in BLOCKS.items():
        out = {}
        specs[block] = []
        for props, path in variants:
            specs[block].append({"props": props, "alts": [spec_alt(path)]})
            if path not in cache:
                cache[path] = generate(path)
            for mask in range(64):
                key = ",".join(["%s=%s" % kv for kv in props.items()] + ["%s=%s" % (PROP[d], "true" if mask >> i & 1 else "false") for i, d in enumerate(DIRS)])
                out[key] = {"model": cache[path](mask)}
        (root / "blockstates" / (block + ".json")).write_text(json.dumps({"variants": out}, separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")
        total += len(out)
    (root / "ctm_specs.json").write_text(json.dumps({"version": 1, "views": views_json(), "mask_tiles": mask_table(), "blocks": specs}, separators=(",", ":")) + "\n",
                                         encoding="utf-8", newline="\n")
    print("convert-ctm: %d blocks, %d models, %d blockstate variants" % (len(BLOCKS), sum(1 for _ in (models / "ctm").rglob("*.json")), total))


main()
