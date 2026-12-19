"""Export the four W7 bodies using FreeCAD's bundled Python interpreter."""
import FreeCAD as App
import MeshPart
import pathlib

root = pathlib.Path(__file__).resolve().parents[1]
source = next((root / "cad/W7").glob("*.FCStd"))
out = root / "cad/W7/STL"
out.mkdir(exist_ok=True)
doc = App.openDocument(str(source))
try:
    files = {"Body": "Тіло_Body.stl", "Body005": "Жовта шестерня_Body005.stl",
             "Body002": "Зелена шестерня_Body002.stl", "Body010": "Кришка_Body010.stl"}
    for name, filename in files.items():
        body = doc.getObject(name)
        if body is None or body.Shape.isNull():
            raise ValueError(f"Missing shape: {name}")
        mesh = MeshPart.meshFromShape(Shape=body.Shape, LinearDeflection=0.1,
                                      AngularDeflection=0.25, Relative=False)
        mesh.write(str(out / filename))
        print(f"{body.Label}: {mesh.CountFacets} triangles")
finally:
    App.closeDocument(doc.Name)
