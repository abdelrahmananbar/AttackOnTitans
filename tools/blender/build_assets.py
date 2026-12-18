"""
Builds every art asset in the game with Blender (5.x), in the style of
early-2000s pre-rendered strategy games: real 3D models, photo textures and
dusk lighting, rendered to sprites.

    blender -b --factory-startup --python-exit-code 1 -P tools/blender/build_assets.py -- \
        --out src/main/resources/game/gui/assets [--only titans,wall,weapons,backdrop,lanes,ui] [--samples 48]

Textures are CC0 from ambientCG (https://ambientcg.com) and are downloaded
into tools/blender/.cache on first run. See CREDITS.md.
"""

import json
import math
import os
import random
import sys
import urllib.request
import zipfile

import bpy
from mathutils import Matrix, Quaternion, Vector

HERE = os.path.dirname(os.path.abspath(__file__))
CACHE = os.path.join(HERE, ".cache")
ARGS = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []


def arg(name, default=None):
    if name in ARGS:
        i = ARGS.index(name)
        return ARGS[i + 1] if i + 1 < len(ARGS) else True
    return default


OUT = os.path.abspath(arg("--out", os.path.join(HERE, "..", "..", "src", "main", "resources", "game", "gui", "assets")))
ONLY = set(arg("--only", "titans,wall,weapons,backdrop,lanes,ui").split(","))
SAMPLES = int(arg("--samples", 48))
TITAN_FILTER = arg("--titan", None)

TEXTURES = {
    "stone": "Bricks100",
    "dirt": "Ground106",
    "grass": "Grass004",
    "rock": "Rock030",
    "wood": "Planks023A",
}


# ----------------------------------------------------------------------------
# Textures
# ----------------------------------------------------------------------------

def texture(key):
    """Returns paths of the colour, roughness and normal maps for a texture, downloading it if needed."""
    asset = TEXTURES[key]
    folder = os.path.join(CACHE, asset)
    color = os.path.join(folder, f"{asset}_1K-JPG_Color.jpg")
    if not os.path.exists(color):
        os.makedirs(folder, exist_ok=True)
        url = f"https://ambientcg.com/get?file={asset}_1K-JPG.zip"
        zpath = os.path.join(folder, "maps.zip")
        req = urllib.request.Request(url, headers={"User-Agent": "attack-on-titans-asset-build"})
        with urllib.request.urlopen(req) as r, open(zpath, "wb") as f:
            f.write(r.read())
        with zipfile.ZipFile(zpath) as z:
            z.extractall(folder)
        os.remove(zpath)
    return {
        "color": color,
        "rough": os.path.join(folder, f"{asset}_1K-JPG_Roughness.jpg"),
        "normal": os.path.join(folder, f"{asset}_1K-JPG_NormalGL.jpg"),
    }


def load_image(path, non_color=False):
    img = bpy.data.images.load(path, check_existing=True)
    if non_color:
        img.colorspace_settings.name = "Non-Color"
    return img


# ----------------------------------------------------------------------------
# Scene, render and lighting
# ----------------------------------------------------------------------------

def reset_scene():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.engine = "CYCLES"
    prefs = bpy.context.preferences.addons["cycles"].preferences
    scene.cycles.device = "CPU"
    for kind in ("OPTIX", "CUDA", "HIP", "METAL"):
        try:
            prefs.compute_device_type = kind
            prefs.get_devices()
            gpus = [d for d in prefs.devices if d.type == kind]
            if gpus:
                for d in prefs.devices:
                    d.use = d.type == kind
                scene.cycles.device = "GPU"
                break
        except TypeError:
            continue
    scene.cycles.samples = SAMPLES
    scene.cycles.use_adaptive_sampling = True
    scene.cycles.adaptive_threshold = 0.03
    scene.cycles.use_denoising = True
    scene.cycles.max_bounces = 6
    scene.render.use_persistent_data = True
    scene.render.image_settings.file_format = "PNG"
    scene.render.image_settings.color_mode = "RGBA"
    # Sprites need a transparent background; the backdrop and lanes switch this off.
    scene.render.film_transparent = True
    scene.render.resolution_percentage = 100
    scene.view_settings.view_transform = "AgX"
    try:
        scene.view_settings.look = "AgX - Base Contrast"
    except TypeError:
        pass
    world = bpy.data.worlds.new("World")
    scene.world = world
    return scene


def set_world_color(color, strength):
    world = bpy.context.scene.world
    bg = next(n for n in world.node_tree.nodes if n.type == "BACKGROUND")
    bg.inputs["Color"].default_value = (*color, 1)
    bg.inputs["Strength"].default_value = strength


def sun(name, rotation_deg, energy, color, angle=5):
    data = bpy.data.lights.new(name, "SUN")
    data.energy = energy
    data.color = color
    data.angle = math.radians(angle)
    ob = bpy.data.objects.new(name, data)
    ob.rotation_euler = [math.radians(a) for a in rotation_deg]
    bpy.context.scene.collection.objects.link(ob)
    return ob


def dusk_sprite_lighting():
    """Warm key from the wall side, a hot rim from the setting sun behind the titans, cool fill."""
    set_world_color((0.10, 0.11, 0.15), 0.6)
    sun("Key", (55, 0, -125), 3.2, (1.0, 0.86, 0.70))
    sun("Rim", (70, 0, 75), 5.5, (1.0, 0.55, 0.28), angle=3)
    sun("Fill", (60, 0, 160), 0.8, (0.55, 0.65, 1.0), angle=20)


def ortho_camera(center_x, center_z, scale, width, height):
    cam_data = bpy.data.cameras.new("Cam")
    cam_data.type = "ORTHO"
    cam_data.ortho_scale = scale
    cam = bpy.data.objects.new("Cam", cam_data)
    cam.location = (center_x, -30, center_z)
    cam.rotation_euler = (math.radians(90), 0, 0)
    bpy.context.scene.collection.objects.link(cam)
    scene = bpy.context.scene
    scene.camera = cam
    scene.render.resolution_x = width
    scene.render.resolution_y = height
    return cam


def use_jpeg(quality=90):
    """Opaque renders (backdrops) are stored as JPEG to keep the repository small."""
    settings = bpy.context.scene.render.image_settings
    settings.file_format = "JPEG"
    settings.color_mode = "RGB"
    settings.quality = quality


def render_to(path):
    scene = bpy.context.scene
    scene.render.filepath = path
    bpy.ops.render.render(write_still=True)


# ----------------------------------------------------------------------------
# Materials
# ----------------------------------------------------------------------------

def _principled(mat):
    return next(n for n in mat.node_tree.nodes if n.type == "BSDF_PRINCIPLED")


def pbr_material(name, key, scale=1.0, tint=(1, 1, 1), roughness_bias=0.0, normal_strength=1.0, metallic=0.0,
                 variation=0.0, grime_height=0.0):
    """Box-projected photo texture, so meshes need no UVs."""
    maps = texture(key)
    mat = bpy.data.materials.new(name)
    nt = mat.node_tree
    bsdf = _principled(mat)
    coord = nt.nodes.new("ShaderNodeTexCoord")
    mapping = nt.nodes.new("ShaderNodeMapping")
    mapping.inputs["Scale"].default_value = (scale, scale, scale)
    nt.links.new(coord.outputs["Object"], mapping.inputs["Vector"])

    def tex(path, non_color):
        t = nt.nodes.new("ShaderNodeTexImage")
        t.image = load_image(path, non_color)
        t.projection = "BOX"
        t.projection_blend = 0.35
        nt.links.new(mapping.outputs["Vector"], t.inputs["Vector"])
        return t

    col = tex(maps["color"], False)
    mix = nt.nodes.new("ShaderNodeMix")
    mix.data_type = "RGBA"
    mix.blend_type = "MULTIPLY"
    mix.inputs["Factor"].default_value = 1.0
    nt.links.new(col.outputs["Color"], mix.inputs["A"])
    mix.inputs["B"].default_value = (*tint, 1)
    result = mix.outputs["Result"]
    if variation > 0:
        # Large, soft colour variation hides the texture's repeat.
        macro = nt.nodes.new("ShaderNodeTexNoise")
        macro.inputs["Scale"].default_value = 0.08
        macro.inputs["Detail"].default_value = 4.0
        nt.links.new(coord.outputs["Object"], macro.inputs["Vector"])
        mramp = nt.nodes.new("ShaderNodeValToRGB")
        mramp.color_ramp.elements[0].color = (1 - variation, 1 - variation * 0.95, 1 - variation * 0.9, 1)
        mramp.color_ramp.elements[1].color = (1, 1, 1, 1)
        nt.links.new(macro.outputs["Fac"], mramp.inputs["Fac"])
        vm = nt.nodes.new("ShaderNodeMix")
        vm.data_type = "RGBA"
        vm.blend_type = "MULTIPLY"
        vm.inputs["Factor"].default_value = 1.0
        nt.links.new(result, vm.inputs["A"])
        nt.links.new(mramp.outputs["Color"], vm.inputs["B"])
        result = vm.outputs["Result"]
    if grime_height > 0:
        # Soot and damp creeping up from the base.
        sep = nt.nodes.new("ShaderNodeSeparateXYZ")
        nt.links.new(coord.outputs["Object"], sep.inputs["Vector"])
        gr = nt.nodes.new("ShaderNodeMapRange")
        gr.inputs["From Min"].default_value = 0.0
        gr.inputs["From Max"].default_value = grime_height
        gr.inputs["To Min"].default_value = 0.45
        gr.inputs["To Max"].default_value = 1.0
        nt.links.new(sep.outputs["Z"], gr.inputs["Value"])
        gm = nt.nodes.new("ShaderNodeMix")
        gm.data_type = "RGBA"
        gm.blend_type = "MULTIPLY"
        gm.inputs["Factor"].default_value = 1.0
        nt.links.new(result, gm.inputs["A"])
        comb = nt.nodes.new("ShaderNodeCombineXYZ")
        for k in ("X", "Y", "Z"):
            nt.links.new(gr.outputs["Result"], comb.inputs[k])
        nt.links.new(comb.outputs["Vector"], gm.inputs["B"])
        result = gm.outputs["Result"]
    nt.links.new(result, bsdf.inputs["Base Color"])

    rough = tex(maps["rough"], True)
    add = nt.nodes.new("ShaderNodeMath")
    add.operation = "ADD"
    add.use_clamp = True
    add.inputs[1].default_value = roughness_bias
    nt.links.new(rough.outputs["Color"], add.inputs[0])
    nt.links.new(add.outputs["Value"], bsdf.inputs["Roughness"])

    nrm = tex(maps["normal"], True)
    nmap = nt.nodes.new("ShaderNodeNormalMap")
    nmap.inputs["Strength"].default_value = normal_strength
    nt.links.new(nrm.outputs["Color"], nmap.inputs["Color"])
    nt.links.new(nmap.outputs["Normal"], bsdf.inputs["Normal"])
    bsdf.inputs["Metallic"].default_value = metallic
    return mat


def flesh_material(name, base, dark, sss=0.15, bump=0.35, ember=None, roughness=0.55, space=None):
    """Skin with blotchy colour variation, sinew bump and optional glowing ember seams.
    All parts of a titan share one texture space (the rig) so the pattern is continuous."""
    mat = bpy.data.materials.new(name)
    nt = mat.node_tree
    bsdf = _principled(mat)
    coord = nt.nodes.new("ShaderNodeTexCoord")
    coord.object = space

    noise = nt.nodes.new("ShaderNodeTexNoise")
    noise.inputs["Scale"].default_value = 6.0
    noise.inputs["Detail"].default_value = 6.0
    nt.links.new(coord.outputs["Object"], noise.inputs["Vector"])
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].color = (*dark, 1)
    ramp.color_ramp.elements[1].color = (*base, 1)
    ramp.color_ramp.elements[0].position = 0.35
    ramp.color_ramp.elements[1].position = 0.65
    nt.links.new(noise.outputs["Fac"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], bsdf.inputs["Base Color"])
    bsdf.inputs["Roughness"].default_value = roughness
    bsdf.inputs["Subsurface Weight"].default_value = sss
    bsdf.inputs["Subsurface Radius"].default_value = (0.2, 0.08, 0.05)
    try:
        bsdf.inputs["Subsurface Scale"].default_value = 0.05
    except KeyError:
        pass

    # Sinew: stretched waves plus fine noise.
    wave = nt.nodes.new("ShaderNodeTexWave")
    wave.inputs["Scale"].default_value = 9.0
    wave.inputs["Distortion"].default_value = 6.0
    wave.inputs["Detail"].default_value = 3.0
    wave.wave_type = "BANDS"
    wave.bands_direction = "Z"
    nt.links.new(coord.outputs["Object"], wave.inputs["Vector"])
    fine = nt.nodes.new("ShaderNodeTexNoise")
    fine.inputs["Scale"].default_value = 40.0
    nt.links.new(coord.outputs["Object"], fine.inputs["Vector"])
    mixb = nt.nodes.new("ShaderNodeMath")
    mixb.operation = "MULTIPLY_ADD"
    mixb.inputs[1].default_value = 0.6 if bump > 0.4 else 0.15
    nt.links.new(wave.outputs["Fac"], mixb.inputs[0])
    nt.links.new(fine.outputs["Fac"], mixb.inputs[2])
    bumpn = nt.nodes.new("ShaderNodeBump")
    bumpn.inputs["Strength"].default_value = bump
    bumpn.inputs["Distance"].default_value = 0.02
    nt.links.new(mixb.outputs["Value"], bumpn.inputs["Height"])
    nt.links.new(bumpn.outputs["Normal"], bsdf.inputs["Normal"])

    if ember:
        # Thin glowing veins: isolines of a low-frequency noise field.
        veins = nt.nodes.new("ShaderNodeTexNoise")
        veins.inputs["Scale"].default_value = 3.5
        veins.inputs["Detail"].default_value = 6.0
        veins.inputs["Roughness"].default_value = 0.6
        nt.links.new(coord.outputs["Object"], veins.inputs["Vector"])
        band = nt.nodes.new("ShaderNodeValToRGB")
        band.color_ramp.interpolation = "LINEAR"
        els = band.color_ramp.elements
        els[0].position = 0.47
        els[0].color = (0, 0, 0, 1)
        els[1].position = 0.5
        els[1].color = (1, 1, 1, 1)
        third = els.new(0.53)
        third.color = (0, 0, 0, 1)
        nt.links.new(veins.outputs["Fac"], band.inputs["Fac"])
        glow = nt.nodes.new("ShaderNodeMath")
        glow.operation = "MULTIPLY"
        glow.inputs[1].default_value = 4.0
        nt.links.new(band.outputs["Color"], glow.inputs[0])
        nt.links.new(glow.outputs["Value"], bsdf.inputs["Emission Strength"])
        bsdf.inputs["Emission Color"].default_value = (*ember, 1)
    return mat


def armor_material(name, space):
    """Rock plates (photo texture) split by dark seams, for the armored titan."""
    mat = pbr_material(name, "rock", scale=1.6, tint=(1.55, 1.4, 1.2), normal_strength=1.6, roughness_bias=0.1)
    nt = mat.node_tree
    bsdf = _principled(mat)
    coord = next(n for n in nt.nodes if n.type == "TEX_COORD")
    coord.object = space
    vor = nt.nodes.new("ShaderNodeTexVoronoi")
    vor.feature = "DISTANCE_TO_EDGE"
    vor.inputs["Scale"].default_value = 6.0
    nt.links.new(coord.outputs["Object"], vor.inputs["Vector"])
    seam = nt.nodes.new("ShaderNodeMapRange")
    seam.clamp = True
    seam.inputs["From Max"].default_value = 0.04
    nt.links.new(vor.outputs["Distance"], seam.inputs["Value"])
    mix = next(n for n in nt.nodes if n.type == "MIX")
    darken = nt.nodes.new("ShaderNodeMix")
    darken.data_type = "RGBA"
    darken.blend_type = "MULTIPLY"
    nt.links.new(mix.outputs["Result"], darken.inputs["A"])
    darken.inputs["B"].default_value = (0.25, 0.2, 0.17, 1)
    inv = nt.nodes.new("ShaderNodeMath")
    inv.operation = "SUBTRACT"
    inv.inputs[0].default_value = 1.0
    nt.links.new(seam.outputs["Result"], inv.inputs[1])
    nt.links.new(inv.outputs["Value"], darken.inputs["Factor"])
    nt.links.new(darken.outputs["Result"], bsdf.inputs["Base Color"])
    return mat


def simple_material(name, color, roughness=0.5, metallic=0.0, emission=None, strength=0.0):
    mat = bpy.data.materials.new(name)
    bsdf = _principled(mat)
    bsdf.inputs["Base Color"].default_value = (*color, 1)
    bsdf.inputs["Roughness"].default_value = roughness
    bsdf.inputs["Metallic"].default_value = metallic
    if emission:
        bsdf.inputs["Emission Color"].default_value = (*emission, 1)
        bsdf.inputs["Emission Strength"].default_value = strength
    return mat


# ----------------------------------------------------------------------------
# Mesh helpers
# ----------------------------------------------------------------------------

def link(ob):
    bpy.context.scene.collection.objects.link(ob)
    return ob


def primitive(kind, name, location=(0, 0, 0), scale=(1, 1, 1), rotation=(0, 0, 0), material=None, segments=24,
              smooth=True):
    import bmesh
    mesh = bpy.data.meshes.new(name)
    bm = bmesh.new()
    if kind == "sphere":
        bmesh.ops.create_uvsphere(bm, u_segments=segments, v_segments=segments // 2, radius=1.0)
    elif kind == "cube":
        bmesh.ops.create_cube(bm, size=2.0)
    elif kind == "cylinder":
        bmesh.ops.create_cone(bm, cap_ends=True, segments=segments, radius1=1.0, radius2=1.0, depth=2.0)
    elif kind == "cone":
        bmesh.ops.create_cone(bm, cap_ends=True, segments=segments, radius1=1.0, radius2=0.0, depth=2.0)
    elif kind == "ico":
        bmesh.ops.create_icosphere(bm, subdivisions=2, radius=1.0)
    bm.to_mesh(mesh)
    bm.free()
    if smooth:
        for p in mesh.polygons:
            p.use_smooth = True
    ob = bpy.data.objects.new(name, mesh)
    ob.location = location
    ob.scale = scale
    ob.rotation_euler = [math.radians(a) for a in rotation]
    if material:
        mesh.materials.append(material)
    return link(ob)


def bevel(ob, width=0.02, segments=2):
    m = ob.modifiers.new("Bevel", "BEVEL")
    m.width = width
    m.segments = segments
    m.limit_method = "ANGLE"
    return m


# ----------------------------------------------------------------------------
# Titans
# ----------------------------------------------------------------------------

# Joints of a 2 m reference body facing -X. N = near side (toward camera, -Y), F = far side.
BASE_JOINTS = {
    "pelvis": (0.0, 0.0, 1.00), "spine": (0.0, 0.0, 1.20), "chest": (0.0, 0.0, 1.42), "neck": (-0.02, 0.0, 1.62),
    "shoulder": (0.0, 0.20, 1.55), "elbow": (0.03, 0.23, 1.27), "wrist": (0.0, 0.24, 1.02), "hand": (-0.02, 0.24, 0.92),
    "hip": (0.0, 0.10, 0.98), "knee": (-0.03, 0.11, 0.55), "ankle": (0.0, 0.11, 0.10), "toe": (-0.16, 0.11, 0.03),
}

BASE_RADII = {
    "pelvis": 0.16, "spine": 0.15, "chest": 0.19, "neck": 0.075, "shoulder": 0.085, "elbow": 0.06, "wrist": 0.045,
    "hand": 0.05, "hip": 0.10, "knee": 0.07, "ankle": 0.05, "toe": 0.04,
}

TITANS = {
    # Pure: soft, pot-bellied, oversized head, short legs and a fixed grin.
    "pure": dict(leg=0.88, arm=1.0, girth=1.75, belly=1.35, shoulders=1.1, head=0.2, lean=4, neck_len=1.0,
                 skin=((0.80, 0.58, 0.47), (0.58, 0.38, 0.30)), hair=(0.10, 0.07, 0.05), grin=True, bump=0.12),
    # Abnormal: lanky, long-armed, hunched forward, wide eyes.
    "abnormal": dict(leg=1.12, arm=1.35, girth=1.15, belly=0.9, shoulders=0.85, head=0.12, lean=24, neck_len=1.5,
                     skin=((0.74, 0.58, 0.52), (0.50, 0.36, 0.32)), hair=(0.20, 0.16, 0.12), wide_eyes=True, bump=0.15),
    # Armored: broad and heavy, covered in rock plates.
    "armored": dict(leg=0.95, arm=1.0, girth=1.9, belly=1.0, shoulders=1.35, head=0.13, lean=6, neck_len=0.7,
                    skin=((0.55, 0.40, 0.33), (0.35, 0.24, 0.20)), plates=True, bump=0.15),
    # Colossal: towering raw sinew with ember seams.
    "colossal": dict(leg=1.05, arm=1.05, girth=1.75, belly=0.95, shoulders=1.3, head=0.13, lean=2, neck_len=0.9,
                     skin=((0.40, 0.09, 0.06), (0.14, 0.03, 0.02)), ember_eyes=True, sss=0.3, bump=0.9),
}

BONES = [
    # name, head joint, tail joint, parent
    ("pelvis", "pelvis", "spine", None),
    ("spine", "spine", "chest", "pelvis"),
    ("chest", "chest", "neck", "spine"),
    ("head", "neck", "headtop", "chest"),
]
for side in ("N", "F"):
    BONES += [
        (f"upperarm.{side}", f"shoulder.{side}", f"elbow.{side}", "chest"),
        (f"forearm.{side}", f"elbow.{side}", f"wrist.{side}", f"upperarm.{side}"),
        (f"hand.{side}", f"wrist.{side}", f"hand.{side}", f"forearm.{side}"),
        (f"thigh.{side}", f"hip.{side}", f"knee.{side}", "pelvis"),
        (f"shin.{side}", f"knee.{side}", f"ankle.{side}", f"thigh.{side}"),
        (f"foot.{side}", f"ankle.{side}", f"toe.{side}", f"shin.{side}"),
    ]

# Which bone moves each skeleton vertex.
VERTEX_BONE = {"pelvis": "pelvis", "spine": "pelvis", "chest": "spine", "neck": "chest"}
for side in ("N", "F"):
    VERTEX_BONE.update({f"shoulder.{side}": "chest", f"elbow.{side}": f"upperarm.{side}",
                        f"wrist.{side}": f"forearm.{side}", f"hand.{side}": f"hand.{side}",
                        f"hip.{side}": "pelvis", f"knee.{side}": f"thigh.{side}",
                        f"ankle.{side}": f"shin.{side}", f"toe.{side}": f"foot.{side}"})

EDGES = [("pelvis", "spine"), ("spine", "chest"), ("chest", "neck")]
for side in ("N", "F"):
    EDGES += [("chest", f"shoulder.{side}"), (f"shoulder.{side}", f"elbow.{side}"), (f"elbow.{side}", f"wrist.{side}"),
              (f"wrist.{side}", f"hand.{side}"), ("pelvis", f"hip.{side}"), (f"hip.{side}", f"knee.{side}"),
              (f"knee.{side}", f"ankle.{side}"), (f"ankle.{side}", f"toe.{side}")]


def titan_joints(p):
    j = {}
    leg_top = 1.0 * p["leg"]
    for name, (x, y, z) in BASE_JOINTS.items():
        if name in ("hip", "knee", "ankle", "toe"):
            z = z * p["leg"]
        elif name in ("pelvis", "spine", "chest", "neck", "shoulder", "elbow", "wrist", "hand"):
            z = z - 1.0 + leg_top
        if name == "neck":
            z = j["chest"][2] + (z - (1.42 - 1.0 + leg_top)) * p["neck_len"]
        if name in ("elbow", "wrist", "hand"):
            sz = 1.55 - 1.0 + leg_top
            z = sz + (z - sz) * p["arm"]
            x = x * p["arm"]
        if name in ("shoulder", "elbow", "wrist", "hand"):
            y = y * p["shoulders"]
        if name in ("shoulder", "elbow", "wrist", "hand", "hip", "knee", "ankle", "toe"):
            j[name + ".N"] = Vector((x, -y, z))
            j[name + ".F"] = Vector((x, y, z))
        else:
            j[name] = Vector((x, y, z))
    j["headtop"] = j["neck"] + Vector((0, 0, p["head"] * 2.2))
    # Hunch: rotate everything above the pelvis forward around the pelvis.
    pivot = j["pelvis"]
    for name in list(j):
        if name.split(".")[0] in ("spine", "chest", "neck", "shoulder", "elbow", "wrist", "hand", "headtop"):
            j[name] = pivot + Matrix.Rotation(math.radians(-p["lean"]), 3, "Y") @ (j[name] - pivot)
    return j


def attach(ob, arm_ob, bone_name):
    """Parents an object to a bone without moving it."""
    bone = arm_ob.data.bones[bone_name]
    # matrix_world is stale until the depsgraph updates; the object has no parent yet, so its basis is its world matrix.
    world = ob.matrix_basis.copy()
    ob.parent = arm_ob
    ob.parent_type = "BONE"
    ob.parent_bone = bone_name
    ob.matrix_parent_inverse = (arm_ob.matrix_world @ bone.matrix_local @ Matrix.Translation((0, bone.length, 0))).inverted()
    ob.matrix_world = world


def build_titan(kind):
    p = TITANS[kind]
    j = titan_joints(p)

    # Armature.
    arm = bpy.data.armatures.new(kind + "_rig")
    arm_ob = link(bpy.data.objects.new(kind + "_rig", arm))
    bpy.context.view_layer.objects.active = arm_ob
    with bpy.context.temp_override(object=arm_ob, active_object=arm_ob, selected_objects=[arm_ob]):
        bpy.ops.object.mode_set(mode="EDIT")
    for name, head, tail, parent in BONES:
        eb = arm.edit_bones.new(name)
        eb.head = j[head]
        eb.tail = j[tail] if (j[tail] - j[head]).length > 1e-4 else j[head] + Vector((0, 0, -0.05))
        eb.roll = 0
        if parent:
            eb.parent = arm.edit_bones[parent]
    with bpy.context.temp_override(object=arm_ob, active_object=arm_ob, selected_objects=[arm_ob]):
        bpy.ops.object.mode_set(mode="OBJECT")

    # Skin-modifier body around a skeleton graph, deformed by the armature.
    names = [n for n in j if n != "headtop"]
    mesh = bpy.data.meshes.new(kind + "_body")
    mesh.from_pydata([tuple(j[n]) for n in names], [(names.index(a), names.index(b)) for a, b in EDGES], [])
    body = link(bpy.data.objects.new(kind + "_body", mesh))
    # Modifier order matters: the armature moves the skeleton, then the skin is built around it.
    arm_mod = body.modifiers.new("Rig", "ARMATURE")
    arm_mod.object = arm_ob
    skin_mod = body.modifiers.new("Skin", "SKIN")
    skin_mod.use_smooth_shade = True
    skin_mod.branch_smoothing = 0.6
    for i, n in enumerate(names):
        base = n.split(".")[0]
        r = BASE_RADII[base] * p["girth"]
        if base == "spine":
            r *= p["belly"]
        sv = mesh.skin_vertices[0].data[i]
        sv.radius = (r, r * (1.15 if base in ("pelvis", "spine", "chest") else 1.0))
        sv.use_root = n == "pelvis"
    for n in names:
        vg = body.vertex_groups.get(VERTEX_BONE[n]) or body.vertex_groups.new(name=VERTEX_BONE[n])
        vg.add([names.index(n)], 1.0, "REPLACE")
    sub = body.modifiers.new("Subsurf", "SUBSURF")
    sub.levels = 2
    sub.render_levels = 2
    body.parent = arm_ob

    if p.get("plates"):
        skin = armor_material(kind + "_armor", arm_ob)
    else:
        skin = flesh_material(kind + "_skin", p["skin"][0], p["skin"][1], sss=p.get("sss", 0.15),
                              bump=p.get("bump", 0.35), ember=p.get("ember"), space=arm_ob)
    mesh.materials.append(skin)

    # Head.
    hr = p["head"]
    neck = j["neck"]
    head_c = neck + Vector((-hr * 0.15, 0, hr * 1.05))
    head = primitive("sphere", kind + "_head", head_c, (hr * 0.95, hr * 0.85, hr * 1.05), material=skin)
    jaw = primitive("sphere", kind + "_jaw", head_c + Vector((-hr * 0.3, 0, -hr * 0.55)),
                    (hr * 0.7, hr * 0.62, hr * 0.5), material=skin)
    brow = primitive("sphere", kind + "_brow", head_c + Vector((-hr * 0.62, 0, hr * 0.25)),
                     (hr * 0.35, hr * 0.7, hr * 0.18), material=skin)
    nose = primitive("cone", kind + "_nose", head_c + Vector((-hr * 0.98, 0, -hr * 0.05)),
                     (hr * 0.16, hr * 0.14, hr * 0.22), (0, -70, 0), material=skin)
    ear = primitive("sphere", kind + "_ear", head_c + Vector((hr * 0.05, -hr * 0.82, 0)),
                    (hr * 0.18, hr * 0.06, hr * 0.26), material=skin)
    parts = [head, jaw, brow, nose, ear]

    eye_mat = simple_material(kind + "_eye", (0.02, 0.015, 0.01), 0.15) if not p.get("ember_eyes") else \
        simple_material(kind + "_eye", (1, 0.6, 0.2), 0.3, emission=(1.0, 0.55, 0.15), strength=12)
    er = hr * (0.2 if p.get("wide_eyes") else 0.13)
    for side in (-1, 1):
        eye = primitive("sphere", kind + "_eye", head_c + Vector((-hr * 0.78, side * hr * 0.33, hr * 0.08)),
                        (er, er, er * (1.0 if p.get("wide_eyes") else 0.8)), material=eye_mat, segments=16)
        parts.append(eye)
    mouth_mat = simple_material(kind + "_mouth", (0.08, 0.02, 0.02), 0.4)
    if p.get("grin"):
        mouth = primitive("sphere", kind + "_mouth", head_c + Vector((-hr * 0.72, -hr * 0.05, -hr * 0.52)),
                          (hr * 0.22, hr * 0.55, hr * 0.06), (0, 0, 0), material=mouth_mat)
        parts.append(mouth)
        teeth_mat = simple_material(kind + "_teeth", (0.85, 0.80, 0.68), 0.35)
        parts.append(primitive("sphere", kind + "_teeth", head_c + Vector((-hr * 0.78, -hr * 0.05, -hr * 0.48)),
                               (hr * 0.15, hr * 0.5, hr * 0.03), material=teeth_mat))
    else:
        parts.append(primitive("sphere", kind + "_mouth", head_c + Vector((-hr * 0.7, 0, -hr * 0.55)),
                               (hr * 0.2, hr * 0.4, hr * 0.035), material=mouth_mat))
    if p.get("hair"):
        hair_mat = simple_material(kind + "_hair", p["hair"], 0.8)
        parts.append(primitive("sphere", kind + "_hair", head_c + Vector((hr * 0.1, 0, hr * 0.28)),
                               (hr * 0.98, hr * 0.9, hr * 0.85), material=hair_mat))
    for part in parts:
        attach(part, arm_ob, "head")

    if p.get("plates"):
        build_plates(kind, j, arm_ob, hr, head_c)
    return arm_ob


def build_plates(kind, j, arm_ob, hr, head_c):
    rock = armor_material(kind + "_plate", arm_ob)
    plates = []

    g = TITANS[kind]["girth"]

    def plate(bone, a, b, width, depth, thickness=0.05):
        width *= g / 1.35
        depth *= g / 1.35
        mid = (j[a] + j[b]) / 2
        length = (j[b] - j[a]).length
        direction = (j[b] - j[a]).normalized()
        ob = primitive("cube", kind + "_plate_" + bone, mid, (width, depth, length * 0.48), material=rock,
                       smooth=False)
        ob.rotation_mode = "QUATERNION"
        ob.rotation_quaternion = Vector((0, 0, 1)).rotation_difference(direction)
        bevel(ob, 0.015, 2)
        bpy.context.view_layer.update()
        attach(ob, arm_ob, bone)
        plates.append(ob)
        return ob

    chest = primitive("sphere", kind + "_breastplate", (j["spine"] + j["neck"]) / 2 + Vector((-0.03 * g, 0, 0.03)),
                      (0.15 * g, 0.2 * g, 0.2), material=rock, segments=12, smooth=False)
    bpy.context.view_layer.update()
    attach(chest, arm_ob, "chest")
    for side in ("N", "F"):
        pad = primitive("sphere", kind + f"_pauldron.{side}", j[f"shoulder.{side}"] + Vector((0, 0, 0.04)),
                        (0.15 * g / 1.35, 0.14 * g / 1.35, 0.1 * g / 1.35), material=rock, segments=12, smooth=False)
        bpy.context.view_layer.update()
        attach(pad, arm_ob, "chest")
    helm = primitive("sphere", kind + "_helm", head_c + Vector((hr * 0.05, 0, hr * 0.2)),
                     (hr * 1.02, hr * 0.92, hr * 0.9), material=rock, segments=12, smooth=False)
    bpy.context.view_layer.update()
    attach(helm, arm_ob, "head")


# ----------------------------------------------------------------------------
# Posing
# ----------------------------------------------------------------------------

def pose(arm_ob, angles, offset=(0, 0, 0)):
    """Rotates bones about the world Y axis (positive swings a hanging limb forward, toward -X)."""
    for pb in arm_ob.pose.bones:
        pb.rotation_mode = "QUATERNION"
        pb.rotation_quaternion = (1, 0, 0, 0)
        pb.location = (0, 0, 0)
    for name, deg in angles.items():
        pb = arm_ob.pose.bones[name]
        rest = pb.bone.matrix_local.to_3x3()
        axis = (rest.inverted() @ Vector((0, 1, 0))).normalized()
        pb.rotation_quaternion = Quaternion(axis, math.radians(deg))
    root = arm_ob.pose.bones["pelvis"]
    root.location = root.bone.matrix_local.to_3x3().inverted() @ Vector(offset)
    bpy.context.view_layer.update()


def walk_pose(t, kind):
    s = math.sin(t)
    c = math.cos(t)
    big = 1.35 if kind == "abnormal" else (0.8 if kind == "colossal" else 1.0)
    a = {
        "thigh.N": 26 * s * big, "thigh.F": -26 * s * big,
        "shin.N": -38 * max(0.0, -math.sin(t + 0.9)) * big, "shin.F": -38 * max(0.0, math.sin(t + 0.9)) * big,
        "foot.N": 8 * s, "foot.F": -8 * s,
        "upperarm.N": -22 * s * big, "upperarm.F": 22 * s * big,
        "forearm.N": 18 + 10 * max(0.0, -s), "forearm.F": 18 + 10 * max(0.0, s),
        "spine": 3 * abs(c), "head": -2 * abs(c),
    }
    if kind == "abnormal":
        a["head"] = 12 * s
        a["chest"] = 6 * s
    return a, (0, 0, -0.035 * abs(c))


def idle_pose(t):
    b = math.sin(t)
    return {"upperarm.N": 4 + 2 * b, "upperarm.F": -3, "forearm.N": 10, "forearm.F": 8, "chest": -2 * b,
            "head": 2 * b, "shin.N": -4, "thigh.N": 3}, (0, 0, -0.01 * (1 + b))


def attack_pose(u):
    """u from 0 to 1: wind up overhead, then slam down at the wall."""
    if u < 0.5:
        k = u / 0.5
        arm, fore, spine = 175 * k, 30 * k, 12 * k
    else:
        k = (u - 0.5) / 0.5
        arm, fore, spine = 175 - 115 * k, 30 - 20 * k, 12 - 34 * k
    return {"upperarm.N": arm, "forearm.N": fore, "upperarm.F": arm * 0.5, "forearm.F": 20, "spine": spine,
            "chest": spine * 0.5, "thigh.N": 18, "shin.N": -10, "thigh.F": -12}, (0, 0, -0.03 * math.sin(u * math.pi))


def death_pose(u, leg_len):
    """Knees buckle, then the body topples backwards, away from the wall."""
    k = u * u * (3 - 2 * u)
    buckle = math.sin(min(1.0, u * 1.6) * math.pi / 2)
    fall = 88 * k
    drop = leg_len * 0.75 * k
    return {"pelvis": fall, "thigh.N": 50 * buckle - 20 * k, "thigh.F": 35 * buckle - 15 * k,
            "shin.N": -70 * buckle + 40 * k, "shin.F": -60 * buckle + 30 * k,
            "upperarm.N": -60 * k, "upperarm.F": -95 * k, "forearm.N": 30 * k, "head": 25 * k,
            "spine": -10 * k}, (leg_len * 0.25 * k, 0, -drop)


ANIMATIONS = [("idle", 4), ("walk", 8), ("attack", 6), ("death", 8)]
CELL = 256


def build_titans():
    out_dir = os.path.join(OUT, "titans")
    os.makedirs(out_dir, exist_ok=True)
    tmp = os.path.join(CACHE, "frames")
    os.makedirs(tmp, exist_ok=True)
    meta = {}
    for kind in TITANS:
        if TITAN_FILTER and kind != TITAN_FILTER:
            continue
        scene = reset_scene()
        dusk_sprite_lighting()
        arm_ob = build_titan(kind)
        j = titan_joints(TITANS[kind])
        top = j["headtop"][2]
        scale = top * 1.4
        cx, cz = 0.16 * scale, scale * 0.5 - 0.08 * scale
        ortho_camera(cx, cz, scale, CELL, CELL)
        leg_len = j["pelvis"][2]

        frames = {}
        for name, count in ANIMATIONS:
            frames[name] = []
            for i in range(count):
                if name == "walk":
                    angles, off = walk_pose(2 * math.pi * i / count, kind)
                elif name == "idle":
                    angles, off = idle_pose(2 * math.pi * i / count)
                elif name == "attack":
                    angles, off = attack_pose(i / (count - 1))
                else:
                    angles, off = death_pose(i / (count - 1), leg_len)
                pose(arm_ob, angles, off)
                path = os.path.join(tmp, f"{kind}_{name}_{i}.png")
                render_to(path)
                frames[name].append(path)

        # Pack the frames into one sheet: one row per animation, top to bottom.
        import numpy as np
        cols = max(c for _, c in ANIMATIONS)
        rows = len(ANIMATIONS)
        sheet_px = np.zeros((rows * CELL, cols * CELL, 4), dtype=np.float32)
        for row, (name, count) in enumerate(ANIMATIONS):
            for col, path in enumerate(frames[name]):
                img = bpy.data.images.load(path)
                buf = np.empty(CELL * CELL * 4, dtype=np.float32)
                img.pixels.foreach_get(buf)
                y0 = (rows - 1 - row) * CELL  # Blender images are stored bottom-up.
                sheet_px[y0:y0 + CELL, col * CELL:(col + 1) * CELL] = buf.reshape(CELL, CELL, 4)
                bpy.data.images.remove(img)
        sheet = bpy.data.images.new(kind + "_sheet", CELL * cols, CELL * rows, alpha=True)
        sheet.pixels.foreach_set(sheet_px.ravel())
        sheet.filepath_raw = os.path.join(out_dir, kind + ".png")
        sheet.file_format = "PNG"
        sheet.save()

        foot_x = (0 - (cx - scale / 2)) / scale * CELL
        foot_y = CELL - (0 - (cz - scale / 2)) / scale * CELL
        meta[kind] = {"cell": CELL, "anchor": [round(foot_x, 1), round(foot_y, 1)],
                      "height": round(top / scale * CELL, 1),
                      "animations": {n: {"row": r, "frames": c} for r, (n, c) in enumerate(ANIMATIONS)}}
        print(f"@@ titan {kind}: sheet written")
    path = os.path.join(out_dir, "titans.json")
    if TITAN_FILTER and os.path.exists(path):
        with open(path) as f:
            old = json.load(f)
        old.update(meta)
        meta = old
    with open(path, "w") as f:
        json.dump(meta, f, indent=2)


# ----------------------------------------------------------------------------
# Shared scenery helpers
# ----------------------------------------------------------------------------

def box(name, lo, hi, material=None, bevel_width=0.0):
    """An axis-aligned box with real dimensions (unit scale), so box-projected textures keep their size."""
    import bmesh
    mesh = bpy.data.meshes.new(name)
    bm = bmesh.new()
    bmesh.ops.create_cube(bm, size=1.0)
    size = Vector(hi) - Vector(lo)
    center = (Vector(hi) + Vector(lo)) / 2
    bmesh.ops.scale(bm, vec=size, verts=bm.verts)
    bmesh.ops.translate(bm, vec=center, verts=bm.verts)
    bm.to_mesh(mesh)
    bm.free()
    ob = link(bpy.data.objects.new(name, mesh))
    if material:
        mesh.materials.append(material)
    if bevel_width:
        bevel(ob, bevel_width, 2)
    return ob


def rock_cutter(name, center, radius, seed):
    """A lumpy icosphere used to knock chunks out of stone."""
    ob = primitive("ico", name, center, (radius, radius * 0.8, radius * 0.9), smooth=False)
    tex = bpy.data.textures.new(name + "_tex", "CLOUDS")
    tex.noise_scale = 0.6
    disp = ob.modifiers.new("Displace", "DISPLACE")
    disp.texture = tex
    disp.strength = 0.5
    disp.texture_coords = "GLOBAL"
    ob.rotation_euler = (seed * 1.3, seed * 0.7, seed * 2.1)
    ob.hide_render = True
    return ob


def cut(target, cutter):
    mod = target.modifiers.new("Cut_" + cutter.name, "BOOLEAN")
    mod.operation = "DIFFERENCE"
    mod.object = cutter
    mod.solver = "EXACT"


def project(point):
    """World point to pixel coordinates (origin top-left) in the active camera."""
    from bpy_extras.object_utils import world_to_camera_view
    scene = bpy.context.scene
    co = world_to_camera_view(scene, scene.camera, Vector(point))
    return [round(co.x * scene.render.resolution_x, 1), round((1 - co.y) * scene.render.resolution_y, 1)]


def sky_world(top, mid, horizon, glow, glow_dir=(-0.6, 1.0, 0.08), strength=1.0):
    """A painted dusk sky: vertical gradient plus a warm glow around the low sun."""
    world = bpy.context.scene.world
    nt = world.node_tree
    bg = next(n for n in nt.nodes if n.type == "BACKGROUND")
    coord = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    nt.links.new(coord.outputs["Generated"], sep.inputs["Vector"])
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    els = ramp.color_ramp.elements
    els[0].position = 0.0
    els[0].color = (*horizon, 1)
    els[1].position = 0.22
    els[1].color = (*top, 1)
    m = els.new(0.05)
    m.color = (*mid, 1)
    nt.links.new(sep.outputs["Z"], ramp.inputs["Fac"])
    dot = nt.nodes.new("ShaderNodeVectorMath")
    dot.operation = "DOT_PRODUCT"
    dot.inputs[1].default_value = Vector(glow_dir).normalized()
    nt.links.new(coord.outputs["Generated"], dot.inputs[0])
    pw = nt.nodes.new("ShaderNodeMath")
    pw.operation = "POWER"
    pw.use_clamp = True
    pw.inputs[1].default_value = 6.0
    nt.links.new(dot.outputs["Value"], pw.inputs[0])
    add = nt.nodes.new("ShaderNodeMix")
    add.data_type = "RGBA"
    add.blend_type = "ADD"
    nt.links.new(pw.outputs["Value"], add.inputs["Factor"])
    nt.links.new(ramp.outputs["Color"], add.inputs["A"])
    add.inputs["B"].default_value = (*glow, 1)
    nt.links.new(add.outputs["Result"], bg.inputs["Color"])
    bg.inputs["Strength"].default_value = strength


def perspective_camera(location, rotation_deg, lens, width, height):
    data = bpy.data.cameras.new("Cam")
    data.lens = lens
    cam = link(bpy.data.objects.new("Cam", data))
    cam.location = location
    cam.rotation_euler = [math.radians(a) for a in rotation_deg]
    scene = bpy.context.scene
    scene.camera = cam
    scene.render.resolution_x = width
    scene.render.resolution_y = height
    return cam


# ----------------------------------------------------------------------------
# The wall: one segment, four states of damage
# ----------------------------------------------------------------------------

def build_wall_segment(state, stone):
    height = 40.0 if state < 3 else 14.0
    parts = [box("wall_body", (-3, -8, 0), (3, 8, height), stone)]
    if state < 3:
        for i in range(7):
            y = -8 + 0.4 + i * 2.35
            if state == 2 and i in (1, 2):
                continue
            parts.append(box(f"merlon_{i}", (1.4, y, height), (3, y + 1.4, height + 3.0), stone, 0.05))
        parts.append(box("parapet_in", (-3, -8, height), (-2.3, 8, height + 1.2), stone))
        parts.append(box("string_course", (2.9, -8, height * 0.62), (3.35, 8, height * 0.62 + 0.8), stone, 0.08))
        parts.append(box("plinth", (2.9, -8, 0), (3.8, 8, 2.5), stone, 0.1))

    body = parts[0]
    rng = random.Random(10 + state)
    cutters = []
    if state >= 1:
        for k in range(2 if state == 1 else 6):
            c = rock_cutter(f"chip_{k}", (3.0, rng.uniform(-7, 7), rng.uniform(height * 0.3, height * 0.95)),
                            rng.uniform(0.9, 1.8) * (1 if state == 1 else 1.4), k)
            cutters.append(c)
    if state == 2:
        cutters.append(rock_cutter("bite", (3.0, -6.5, height + 0.5), 5.5, 9))
    if state == 3:
        for k in range(5):
            cutters.append(rock_cutter(f"ruin_{k}", (rng.uniform(-3, 3), -8 + k * 4, height + rng.uniform(-1, 1.5)),
                                       rng.uniform(3.0, 4.5), k + 3))
    for c in cutters:
        for p in parts:
            cut(p, c)

    if state >= 2:
        rubble_mat = stone
        for k in range(14 if state == 3 else 6):
            r = rng.uniform(0.5, 1.6) if state == 3 else rng.uniform(0.4, 1.0)
            ob = primitive("ico", f"rubble_{k}", (rng.uniform(3.2, 9.5), rng.uniform(-8, 8), r * 0.5),
                           (r, r * 0.9, r * 0.7), (rng.uniform(0, 90), rng.uniform(0, 90), rng.uniform(0, 90)),
                           material=rubble_mat, smooth=False)
            ob.data.transform(Matrix.Diagonal((*ob.scale, 1)))
            ob.scale = (1, 1, 1)
    return parts


def build_wall():
    out_dir = os.path.join(OUT, "wall")
    os.makedirs(out_dir, exist_ok=True)
    meta = {}
    for state in range(4):
        reset_scene()
        dusk_sprite_lighting()
        stone = pbr_material("stone", "stone", scale=0.075, tint=(0.82, 0.8, 0.76), normal_strength=1.3,
                             variation=0.35, grime_height=16.0)
        sun("Front", (70, 0, 0), 0.9, (0.9, 0.85, 0.8), angle=20)
        root = bpy.data.objects.new("wall_root", None)
        link(root)
        for p in build_wall_segment(state, stone):
            p.parent = root
        for ob in bpy.data.objects:
            if ob.name.startswith("rubble_"):
                ob.parent = root
        root.rotation_euler = (0, 0, math.radians(-32))
        bpy.context.view_layer.update()
        width, height = 256, 512
        scale = 48.0 * width / height * 2  # ortho scale spans the wider image axis
        ortho_camera(1.0, 23.0, 48.0, width, height)
        bpy.context.scene.camera.data.sensor_fit = "VERTICAL"
        render_to(os.path.join(out_dir, f"wall_{state}.png"))
        face_base = root.matrix_world @ Vector((3.8, -8, 0))
        meta[f"wall_{state}"] = {
            "ground": project(root.matrix_world @ Vector((3.0, 0, 0)))[1],
            "face": project(root.matrix_world @ Vector((3.0, -8, 0)))[0],
            "top": project(root.matrix_world @ Vector((3.0, 0, 43 if state < 3 else 14)))[1],
            "size": [width, height],
        }
        print(f"@@ wall state {state}")
    with open(os.path.join(out_dir, "wall.json"), "w") as f:
        json.dump(meta, f, indent=2)


# ----------------------------------------------------------------------------
# Weapons: small models that sit on the wall and double as shop icons
# ----------------------------------------------------------------------------

def build_weapon(code, wood, iron, brass):
    parts = []

    def cyl(name, loc, radius, depth, rot, mat, r2=None):
        ob = primitive("cylinder" if r2 is None else "cone", name, loc, (radius, radius, depth / 2), rot, mat, 20)
        parts.append(ob)
        return ob

    if code in (1, 3):
        # Field carriage with two wheels.
        parts.append(box("carriage", (-0.7, -0.25, 0.25), (0.5, 0.25, 0.55), wood, 0.03))
        for side in (-0.32, 0.32):
            w = cyl("wheel", (-0.1, side, 0.35), 0.35, 0.08, (90, 0, 0), wood)
            cyl("hub", (-0.1, side * 1.1, 0.35), 0.08, 0.1, (90, 0, 0), iron)
        if code == 1:
            barrel = cyl("barrel", (0.25, 0, 0.72), 0.16, 1.5, (0, 82, 0), iron)
            cyl("muzzle", (0.98, 0, 0.82), 0.2, 0.12, (0, 82, 0), brass)
            cyl("band", (-0.2, 0, 0.66), 0.19, 0.1, (0, 82, 0), brass)
            parts.append(primitive("sphere", "breech", (-0.48, 0, 0.62), (0.14, 0.14, 0.14), material=iron))
        else:
            for k, elev in enumerate((70, 82, 94)):
                z = 0.66 + k * 0.17
                cyl(f"tube{k}", (0.25, 0, z), 0.09, 1.2, (0, elev, 0), iron)
                cyl(f"ring{k}", (0.83, 0, z + (0.12 * (82 - elev) / 12)), 0.11, 0.08, (0, elev, 0), brass)
            parts.append(box("rack", (-0.45, -0.15, 0.55), (-0.15, 0.15, 1.2), wood, 0.02))
    elif code == 2:
        # Long-range spear launcher: a heavy crossbow on a stand.
        parts.append(box("stock", (-0.8, -0.08, 0.85), (0.8, 0.08, 1.0), wood, 0.02))
        for side in (-1, 1):
            arm = cyl("bow", (0.55, side * 0.45, 0.95), 0.04, 0.95, (side * 75, 0, 0), wood)
        cyl("string", (0.15, 0, 0.95), 0.012, 1.7, (90, 0, 0), simple_material("cord", (0.7, 0.62, 0.45), 0.8))
        cyl("bolt", (0.25, 0, 1.06), 0.03, 1.9, (0, 90, 0), wood)
        parts.append(primitive("cone", "tip", (1.27, 0, 1.06), (0.06, 0.06, 0.16), (0, 90, 0), iron, 12))
        for side in (-1, 1):
            cyl("leg", (0, side * 0.25, 0.42), 0.04, 0.95, (side * 18, 0, 0), wood)
        cyl("post", (0.0, 0, 0.45), 0.05, 0.9, (0, 0, 0), iron)
    else:
        # Spike trap: iron spikes on a timber sled.
        parts.append(box("sled", (-0.75, -0.35, 0), (0.75, 0.35, 0.18), wood, 0.02))
        rng = random.Random(4)
        for i in range(5):
            for j in range(2):
                h = rng.uniform(0.55, 0.85)
                parts.append(primitive("cone", f"spike{i}{j}", (-0.55 + i * 0.27, -0.15 + j * 0.3, 0.18 + h / 2),
                                       (0.06, 0.06, h / 2), (rng.uniform(-8, 8), rng.uniform(-8, 8), 0), iron, 10))
        cyl("chain", (0, 0.36, 0.12), 0.03, 1.4, (0, 90, 0), iron)
    return parts


def build_weapons():
    out_dir = os.path.join(OUT, "weapons")
    os.makedirs(out_dir, exist_ok=True)
    for code in (1, 2, 3, 4):
        reset_scene()
        dusk_sprite_lighting()
        wood = pbr_material("wood", "wood", scale=1.5, tint=(1.15, 0.95, 0.75))
        iron = simple_material("iron", (0.16, 0.16, 0.17), 0.42, 1.0)
        brass = simple_material("brass", (0.78, 0.56, 0.22), 0.3, 1.0)
        root = bpy.data.objects.new("weapon_root", None)
        link(root)
        for p in build_weapon(code, wood, iron, brass):
            p.parent = root
        root.rotation_euler = (math.radians(8), 0, math.radians(-28))
        ortho_camera(0.15, 0.75, 2.7, 160, 160)
        render_to(os.path.join(out_dir, f"weapon_{code}.png"))
        print(f"@@ weapon {code}")


# ----------------------------------------------------------------------------
# Title backdrop: the name carved into a great wall at dusk
# ----------------------------------------------------------------------------

def carve_text(text, size, center, depth, font):
    cu = bpy.data.curves.new("txt_" + text, "FONT")
    cu.body = text
    cu.size = size
    cu.extrude = depth
    cu.align_x = "CENTER"
    cu.align_y = "CENTER"
    cu.space_character = 1.12
    if font:
        cu.font = font
    ob = link(bpy.data.objects.new("txt_" + text, cu))
    ob.location = center
    ob.rotation_euler = (math.radians(90), 0, 0)
    bpy.context.view_layer.update()
    deps = bpy.context.evaluated_depsgraph_get()
    mesh = bpy.data.meshes.new_from_object(ob.evaluated_get(deps))
    cutter = link(bpy.data.objects.new("cut_" + text, mesh))
    cutter.matrix_world = ob.matrix_world.copy()
    bpy.data.objects.remove(ob)
    cutter.hide_render = True
    return cutter


def build_backdrop():
    out_dir = os.path.join(OUT, "backdrop")
    os.makedirs(out_dir, exist_ok=True)
    reset_scene()
    scene = bpy.context.scene
    scene.render.film_transparent = False
    scene.cycles.samples = max(SAMPLES, 64)
    sky_world((0.012, 0.016, 0.035), (0.10, 0.06, 0.09), (0.55, 0.24, 0.10), (0.9, 0.35, 0.1), (-0.8, 1, 0.05),
              1.0)
    stone = pbr_material("stone", "stone", scale=0.1, tint=(0.8, 0.77, 0.72), normal_strength=1.4, variation=0.45,
                         grime_height=14.0)
    dirt = pbr_material("dirt", "dirt", scale=0.12, tint=(0.62, 0.55, 0.47), roughness_bias=0.35, variation=0.35)

    wall = box("wall", (-60, 0, 0), (60, 8, 26), stone)
    for i in range(40):
        x = -60 + i * 3.0
        box(f"merlon{i}", (x, 0, 26), (x + 1.7, 1.4, 28.4), stone, 0.06)
    box("walk", (-60, 1.4, 26), (60, 8, 26.6), stone)
    box("plinth", (-60, -1.0, 0), (60, 0.2, 2.2), stone, 0.12)
    box("course", (-60, -0.35, 21.5), (60, 0.2, 22.2), stone, 0.06)

    font = None
    for path in ("C:/Windows/Fonts/georgiab.ttf", "C:/Windows/Fonts/timesbd.ttf",
                 "/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf"):
        if os.path.exists(path):
            font = bpy.data.fonts.load(path)
            break
    cut(wall, carve_text("ATTACK  ON", 3.4, (0, 0.4, 18.2), 0.6, font))
    cut(wall, carve_text("TITANS", 10.5, (0, 0.6, 10.8), 0.9, font))

    ground = box("ground", (-200, -200, -0.5), (200, 60, 0), dirt)
    rng = random.Random(3)
    rock = pbr_material("rock", "rock", scale=0.6, tint=(0.9, 0.82, 0.72))
    for k in range(26):
        r = rng.uniform(0.2, 0.9)
        ob = primitive("ico", f"stone{k}", (rng.uniform(-30, 30), rng.uniform(-30, -2), r * 0.3),
                       (r, r * 0.8, r * 0.55), (rng.uniform(0, 60), rng.uniform(0, 60), rng.uniform(0, 90)),
                       material=rock, smooth=False)

    # Low raking light from the left keeps the carving readable; a warm rim from the glow behind.
    sun("Raking", (80, 0, -62), 4.0, (1.0, 0.72, 0.48), angle=1)
    sun("Moon", (40, 0, 20), 0.35, (0.55, 0.65, 1.0), angle=10)
    fog = box("haze", (-200, -60, 0), (200, -1.2, 12))
    vol = bpy.data.materials.new("haze")
    vol_nt = vol.node_tree
    for n in list(vol_nt.nodes):
        if n.type == "BSDF_PRINCIPLED":
            vol_nt.nodes.remove(n)
    out = next(n for n in vol_nt.nodes if n.type == "OUTPUT_MATERIAL")
    pv = vol_nt.nodes.new("ShaderNodeVolumePrincipled")
    pv.inputs["Density"].default_value = 0.006
    pv.inputs["Color"].default_value = (0.9, 0.7, 0.55, 1)
    vol_nt.links.new(pv.outputs["Volume"], out.inputs["Volume"])
    fog.data.materials.append(vol)

    perspective_camera((0, -70, 2.0), (99, 0, 0), 30, 1600, 1000)
    use_jpeg()
    render_to(os.path.join(out_dir, "menu.jpg"))
    meta = {"size": [1600, 1000], "wallBase": project((0, 0, 0))[1], "wallTop": project((0, 0, 28.4))[1]}
    with open(os.path.join(out_dir, "menu.json"), "w") as f:
        json.dump(meta, f, indent=2)
    print("@@ backdrop")


# ----------------------------------------------------------------------------
# Lane backgrounds, one per battle phase
# ----------------------------------------------------------------------------

PHASE_SKIES = {
    "early": dict(top=(0.015, 0.025, 0.07), mid=(0.10, 0.08, 0.16), horizon=(0.45, 0.25, 0.18), glow=(0.45, 0.2, 0.08)),
    "intense": dict(top=(0.03, 0.02, 0.03), mid=(0.30, 0.11, 0.05), horizon=(0.95, 0.45, 0.12), glow=(1.0, 0.45, 0.1)),
    "grumbling": dict(top=(0.05, 0.01, 0.015), mid=(0.30, 0.04, 0.03), horizon=(0.85, 0.12, 0.05),
                      glow=(1.0, 0.15, 0.03)),
}


def build_lanes():
    out_dir = os.path.join(OUT, "lanes")
    os.makedirs(out_dir, exist_ok=True)
    for phase, sky in PHASE_SKIES.items():
        reset_scene()
        scene = bpy.context.scene
        scene.render.film_transparent = False
        sky_world(sky["top"], sky["mid"], sky["horizon"], sky["glow"], (0.2, 1.0, 0.04), 1.0)
        dirt = pbr_material("dirt", "dirt", scale=0.35, tint=(0.62, 0.55, 0.47), roughness_bias=0.4, variation=0.4)
        grass = pbr_material("grass", "grass", scale=0.1, tint=(0.45, 0.42, 0.25))
        rock = pbr_material("rock", "rock", scale=0.5, tint=(0.85, 0.78, 0.7))
        box("ground", (-300, -5, -0.5), (300, 400, 0), dirt)

        # Rolling hills in the distance.
        import bmesh
        mesh = bpy.data.meshes.new("hills")
        bm = bmesh.new()
        bmesh.ops.create_grid(bm, x_segments=160, y_segments=20, size=1.0)
        bmesh.ops.scale(bm, vec=(420, 60, 1), verts=bm.verts)
        bm.to_mesh(mesh)
        bm.free()
        hills = link(bpy.data.objects.new("hills", mesh))
        hills.location = (0, 260, -1)
        tex = bpy.data.textures.new("hills_tex", "CLOUDS")
        tex.noise_scale = 60
        d = hills.modifiers.new("Displace", "DISPLACE")
        d.texture = tex
        d.strength = 55
        d.texture_coords = "GLOBAL"
        mesh.materials.append(grass)
        rng = random.Random(5)
        for k in range(60):
            r = rng.uniform(0.15, 1.2)
            primitive("ico", f"rock{k}", (rng.uniform(-60, 60), rng.uniform(14, 90), r * 0.25),
                      (r, r * 0.8, r * 0.5), (rng.uniform(0, 60), rng.uniform(0, 60), rng.uniform(0, 90)),
                      material=rock, smooth=False)
        sun("Low", (86, 0, 190), 2.2, (1.0, 0.55, 0.3), angle=2)
        sun("Fill", (50, 0, 0), 0.4, (0.6, 0.65, 1.0), angle=15)
        perspective_camera((0, -6, 2.2), (87, 0, 0), 26, 1600, 360)
        use_jpeg()
        render_to(os.path.join(out_dir, f"lane_{phase}.jpg"))
        print(f"@@ lane {phase}")


# ----------------------------------------------------------------------------
# Interface textures: scaled-down copies of the photo textures
# ----------------------------------------------------------------------------

def build_ui():
    """Darkened, scaled-down photo textures for the interface panels and buttons."""
    import numpy as np
    out_dir = os.path.join(OUT, "ui")
    os.makedirs(out_dir, exist_ok=True)
    for key, name, gain in (("wood", "wood", 0.55), ("stone", "stone", 0.42)):
        img = bpy.data.images.load(texture(key)["color"])
        img.scale(384, 384)
        px = np.empty(384 * 384 * 4, dtype=np.float32)
        img.pixels.foreach_get(px)
        px = px.reshape(-1, 4)
        px[:, :3] *= gain
        img.pixels.foreach_set(px.ravel())
        img.filepath_raw = os.path.join(out_dir, name + ".jpg")
        img.file_format = "JPEG"
        img.save()
        print(f"@@ ui {name}")


# ----------------------------------------------------------------------------

def main():
    os.makedirs(OUT, exist_ok=True)
    random.seed(7)
    if "titans" in ONLY:
        build_titans()
    if "wall" in ONLY:
        build_wall()
    if "weapons" in ONLY:
        build_weapons()
    if "backdrop" in ONLY:
        build_backdrop()
    if "lanes" in ONLY:
        build_lanes()
    if "ui" in ONLY:
        build_ui()
    print("@@ done")


main()
