package gal.usc.etse.es.motorhome.service;

// Misma validación para fotos de publicaciones y motos.
final class PhotoValidation {
    private PhotoValidation() { }

    static void validate(byte[] photo) {
        if (photo == null) return;
        boolean jpeg = photo.length > 3 && (photo[0] & 255) == 255 && (photo[1] & 255) == 216 && (photo[2] & 255) == 255;
        boolean png = photo.length > 8 && (photo[0] & 255) == 137 && photo[1] == 80 && photo[2] == 78 && photo[3] == 71;
        boolean webp = photo.length > 12 && photo[0] == 82 && photo[1] == 73 && photo[2] == 70 && photo[3] == 70
                && photo[8] == 87 && photo[9] == 69 && photo[10] == 66 && photo[11] == 80;
        if (photo.length > 2097152 || !(jpeg || png || webp))
            throw new gal.usc.etse.es.motorhome.exception.BadRequestException("La foto debe ser JPEG, PNG o WebP y no superar 2 MB");
    }

}
