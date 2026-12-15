package com.plateau.app.di

import com.plateau.app.data.ml.MlKitBodyAnalyzer
import com.plateau.app.domain.service.BodyAnalyzer
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class MlModule {
    @Binds
    abstract fun bindBodyAnalyzer(impl: MlKitBodyAnalyzer): BodyAnalyzer
}
