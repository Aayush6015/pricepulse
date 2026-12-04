package com.pricepulse.pricepulse_backend.application.service;

import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.CanonicalProduct;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.StoreListing;

public record ResolvedListingResult (

    CanonicalProduct canonicalProduct,
    StoreListing storeListing,
    boolean newlyCreatedListing,
    boolean matchedExistingCanonicalProduct
    
){}
