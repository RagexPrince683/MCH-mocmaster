"""Blender background entry point. Receives JSON from preview.py via a temp directory."""
import json
from pathlib import Path
import sys

import bpy
from mathutils import Vector

DIRECTIONS = {
    "front": (0, -1, 0), "rear": (0, 1, 0), "left": (1, 0, 0), "right": (-1, 0, 0),
    "top": (0, 0, 1), "overhead": (0, 0, 1), "three-quarter": (1, -1.55, 0.85),
    "front-right-three-quarter": (-1, -1.55, 0.85), "rear-three-quarter": (-1, 1.55, 0.85),
    "rear-left-three-quarter": (1, 1.55, 0.85),
}


def material(index, spec):
    name = "MQO surface {}".format(index)
    mat = bpy.data.materials.get(name) or bpy.data.materials.new(name)
    mat.use_nodes = True
    nodes = mat.node_tree.nodes
    nodes.clear()
    output = nodes.new("ShaderNodeOutputMaterial")
    diffuse = nodes.new("ShaderNodeBsdfDiffuse")
    diffuse.inputs["Color"].default_value = spec["color"]
    links = mat.node_tree.links
    visible = None
    if spec["texture"]:
        texture = nodes.new("ShaderNodeTexImage")
        texture.image = bpy.data.images.load(spec["texture"], check_existing=True)
        texture.interpolation = "Closest"
        links.new(texture.outputs["Color"], diffuse.inputs["Color"])
        cutoff = nodes.new("ShaderNodeMath")
        cutoff.operation = "GREATER_THAN"
        links.new(texture.outputs["Alpha"], cutoff.inputs[0])
        cutoff.inputs[1].default_value = 0.001
        visible = cutoff.outputs[0]
        if spec.get("fractional"):
            alpha = nodes.new("ShaderNodeMath")
            alpha.operation = "MULTIPLY"
            links.new(visible, alpha.inputs[0])
            links.new(texture.outputs["Alpha"], alpha.inputs[1])
            visible = alpha.outputs[0]
    if not spec.get("two_sided"):
        front = nodes.new("ShaderNodeMath")
        front.operation = "SUBTRACT"
        front.inputs[0].default_value = 1
        links.new(nodes.new("ShaderNodeNewGeometry").outputs["Backfacing"], front.inputs[1])
        if visible is None:
            visible = front.outputs[0]
        else:
            mask = nodes.new("ShaderNodeMath")
            mask.operation = "MULTIPLY"
            links.new(visible, mask.inputs[0])
            links.new(front.outputs[0], mask.inputs[1])
            visible = mask.outputs[0]
    if visible is not None:
        transparent = nodes.new("ShaderNodeBsdfTransparent")
        mix = nodes.new("ShaderNodeMixShader")
        links.new(visible, mix.inputs[0])
        links.new(transparent.outputs[0], mix.inputs[1])
        links.new(diffuse.outputs[0], mix.inputs[2])
        links.new(mix.outputs[0], output.inputs["Surface"])
    else:
        links.new(diffuse.outputs[0], output.inputs["Surface"])
    return mat


def asset_mesh(asset):
    mesh = bpy.data.meshes.new("MQO geometry")
    mesh.from_pydata(asset["vertices"], [], [face[0] for face in asset["faces"]])
    mesh.update()
    obj = bpy.data.objects.new(asset["label"], mesh)
    bpy.context.collection.objects.link(obj)
    for i, spec in enumerate(asset["materials"]):
        obj.data.materials.append(material(i, spec))
    uv = mesh.uv_layers.new(name="MQO UV")
    for polygon, (_, corners, index, smooth) in zip(mesh.polygons, asset["faces"]):
        polygon.material_index = index
        polygon.use_smooth = smooth
        for i, point in zip(polygon.loop_indices, corners):
            uv.data[i].uv = point
    return obj


def main(job):
    data = json.loads(job.read_text(encoding="utf-8"))
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.engine = "CYCLES"
    scene.cycles.samples = 16
    scene.cycles.use_denoising = True
    scene.cycles.transparent_max_bounces = 32
    scene.render.threads_mode = "FIXED"
    scene.render.threads = 4
    scene.render.resolution_x = scene.render.resolution_y = data["size"]
    scene.render.resolution_percentage = 100
    scene.render.image_settings.file_format = "PNG"
    if data["transparent"]:
        scene.render.film_transparent = True
        scene.render.image_settings.color_mode = "RGBA"
    scene.view_settings.view_transform = "Standard"
    world = bpy.data.worlds.new("Preview fill")
    world.use_nodes = True
    world.node_tree.nodes["Background"].inputs[0].default_value = (0.34, 0.39, 0.48, 1)
    world.node_tree.nodes["Background"].inputs[1].default_value = 0.8
    scene.world = world

    low, high = map(Vector, data["bounds"])
    center = (low + high) * 0.5
    radius = max((high - low).length * 0.5, 0.1)
    if data["ground"] is not None:
        bpy.ops.mesh.primitive_plane_add(size=radius * 16, location=(center.x, center.y, data["ground"]))
        floor = bpy.context.object
        floor.data.materials.append(material(-1, {"texture": None, "color": (0.15, 0.17, 0.20, 1)}))
    for axis, power in (((-4, -3, 6), 180), ((3, 4, 3), 100)):
        light = bpy.data.lights.new("Area", "AREA")
        light.energy = power * radius ** 2
        light.shape = "DISK"
        light.size = radius * 2
        obj = bpy.data.objects.new("Area", light)
        bpy.context.collection.objects.link(obj)
        obj.location = center + Vector(axis) * radius
        obj.rotation_euler = (center - obj.location).to_track_quat("-Z", "Y").to_euler()

    camera = bpy.data.cameras.new("Orthographic camera")
    camera.type = "ORTHO"
    camera.ortho_scale = radius * 2.24
    camera.clip_end = max(100, radius * 40)
    obj = bpy.data.objects.new("Orthographic camera", camera)
    bpy.context.collection.objects.link(obj)
    scene.camera = obj
    for i, asset in enumerate(data["assets"]):
        mesh = asset_mesh(asset)
        for j, view in enumerate(data["views"]):
            axis = Vector(DIRECTIONS[view]).normalized()
            obj.location = center + axis * radius * 3
            if view in ("top", "overhead"):
                obj.rotation_euler = (0, 0, 3.141592653589793 if view == "top" else 1.5707963267948966)
            else:
                obj.rotation_euler = (-axis).to_track_quat("-Z", "Y").to_euler()
            scene.render.filepath = str(job.with_name("{}-{}.png".format(i, j)))
            bpy.ops.render.render(write_still=True)
        data_block = mesh.data
        bpy.data.objects.remove(mesh, do_unlink=True)
        bpy.data.meshes.remove(data_block)


if __name__ == "__main__":
    main(Path(sys.argv[sys.argv.index("--") + 1]))
