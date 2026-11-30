package br.com.movva.fakes

import kotlinx.io.IOException
import kotlinx.serialization.SerializationException

// Erros que os data sources reais lançam, usados pelos dublês para simular cada falha.

/** Como a rede caída chega do Ktor/supabase-kt (HttpRequestException é uma IOException). */
fun erroSemConexao(): Exception = IOException("Unable to resolve host")

/** Servidor respondeu algo que não dá para ler (ex.: página de erro em vez de JSON). */
fun erroRespostaInvalida(): Exception = SerializationException("Unexpected JSON token")
