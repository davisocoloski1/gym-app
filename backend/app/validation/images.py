from hashlib import sha256
from io import BytesIO

from fastapi import HTTPException, UploadFile
from PIL import Image, ImageOps, UnidentifiedImageError

MAX_IMAGE_BYTES = 2 * 1024 * 1024
MAX_IMAGE_SIDE = 1280


def read_photo(upload: UploadFile) -> tuple[str, bytes]:
    try:
        if upload.content_type != "image/jpeg":
            raise HTTPException(status_code=415, detail="Use a JPEG photograph.")
        raw = upload.file.read(MAX_IMAGE_BYTES + 1)
        if len(raw) > MAX_IMAGE_BYTES:
            raise HTTPException(status_code=413, detail="Photo exceeds 2 MB.")
        try:
            with Image.open(BytesIO(raw)) as image:
                if image.format != "JPEG":
                    raise HTTPException(
                        status_code=415, detail="Use a JPEG photograph."
                    )
                if max(image.size) > MAX_IMAGE_SIDE:
                    raise HTTPException(
                        status_code=422, detail="Photo exceeds 1280 pixels."
                    )
                # Copy pixels only, so EXIF (including location) is excluded.
                pixels = ImageOps.exif_transpose(image).convert("RGB")
                clean = Image.new("RGB", pixels.size)
                clean.paste(pixels)
                buffer = BytesIO()
                clean.save(buffer, format="JPEG", quality=85)
                return sha256(raw).hexdigest(), buffer.getvalue()
        except (
            UnidentifiedImageError,
            OSError,
            ValueError,
            Image.DecompressionBombError,
        ):
            raise HTTPException(
                status_code=422, detail="Invalid JPEG photograph."
            ) from None
    finally:
        upload.file.close()
