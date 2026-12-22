from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, File, Form, HTTPException, Response, UploadFile
from pydantic import ValidationError

from app.auth.dependencies import CurrentUser, Database
from app.validation import service
from app.validation.images import read_photo
from app.validation.schemas import PhotoAnalysisResponse, PhotoMetadata

router = APIRouter(prefix="/api/v1/validation/photos", tags=["photo validation"])


@router.post(
    "",
    response_model=PhotoAnalysisResponse,
    responses={
        202: {"model": PhotoAnalysisResponse, "description": "Analysis pending"},
        429: {"description": "Photo analysis limit reached"},
        409: {"description": "Conflicting capture or session"},
        413: {"description": "Photograph too large"},
        415: {"description": "Unsupported photograph format"},
    },
)
def validate(
    db: Database,
    user: CurrentUser,
    response: Response,
    metadata: Annotated[str, Form()],
    photo: Annotated[UploadFile, File()],
) -> PhotoAnalysisResponse:
    try:
        data = PhotoMetadata.model_validate_json(metadata)
    except ValidationError:
        photo.file.close()
        raise HTTPException(status_code=422, detail="Invalid photo metadata.") from None
    image_digest, image = read_photo(photo)
    analysis = service.validate_photo(db, user, data, image_digest, image)
    if analysis.status == "pending":
        response.status_code = 202
        response.headers["Retry-After"] = "5"
    return PhotoAnalysisResponse.model_validate(analysis)


@router.get("/{photo_id}", response_model=PhotoAnalysisResponse)
def get_result(
    photo_id: UUID, db: Database, user: CurrentUser
) -> PhotoAnalysisResponse:
    return PhotoAnalysisResponse.model_validate(
        service.get_analysis(db, user, photo_id)
    )
