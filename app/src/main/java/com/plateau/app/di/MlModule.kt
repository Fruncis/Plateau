package com.plateau.app.di

import com.plateau.app.data.ml.MlKitBodyAnalyzer
import com.plateau.app.domain.service.BodyAnalyzer
import com.plateau.app.ui.photo.AndroidPhotoDecoder
import com.plateau.app.ui.photo.PhotoDecoder
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class MlModule {
    @Binds
    abstract fun bindBodyAnalyzer(impl: MlKitBodyAnalyzer): BodyAnalyzer

    @Binds
    abstract fun bindPhotoDecoder(impl: AndroidPhotoDecoder): PhotoDecoder
}
