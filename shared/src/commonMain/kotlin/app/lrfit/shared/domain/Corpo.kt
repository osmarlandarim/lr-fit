package app.lrfit.shared.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** RF09 — Dados pessoais e preferencias (tabela usuario). Datas em ISO "yyyy-MM-dd". */
@Serializable
data class Perfil(
    val nome: String? = null,
    val nascimento: String? = null,
    val sexo: Sexo? = null,
    val alturaCm: Double? = null,
    /** Um ou mais objetivos, na ordem em que foram marcados; o primeiro e o principal. */
    val objetivos: List<Objetivo> = emptyList(),
    val descansoPadraoS: Int = 60,
    val metaTreinosSemana: Int? = null,
)

@Serializable
enum class Sexo(val rotulo: String) {
    @SerialName("feminino") FEMININO("Feminino"),
    @SerialName("masculino") MASCULINO("Masculino"),
    @SerialName("outro") OUTRO("Outro"),
}

@Serializable
enum class Objetivo(val rotulo: String) {
    @SerialName("hipertrofia") HIPERTROFIA("Hipertrofia"),
    @SerialName("emagrecimento") EMAGRECIMENTO("Emagrecimento"),
    @SerialName("condicionamento") CONDICIONAMENTO("Condicionamento"),
}

/** RF09 / RF15 — Um registro de peso e medidas em uma data (tabela medida_corporal). */
@Serializable
data class Medida(
    val id: String,
    val data: String,
    val pesoKg: Double? = null,
    val gorduraPct: Double? = null,
    val bracoCm: Double? = null,
    val peitoCm: Double? = null,
    val pescocoCm: Double? = null,
    val ombrosCm: Double? = null,
    val antebracoCm: Double? = null,
    val cinturaCm: Double? = null,
    val quadrilCm: Double? = null,
    val coxaCm: Double? = null,
    val panturrilhaCm: Double? = null,
) {
    val vazia: Boolean get() = CampoMedida.entries.all { it.valor(this) == null }
}

/** Campos de [Medida], para formularios, graficos e validacao. */
enum class CampoMedida(val rotulo: String, val unidade: String, val minimo: Double, val maximo: Double) {
    PESO("Peso", "kg", 20.0, 400.0),
    GORDURA("Gordura corporal", "%", 2.0, 70.0),
    PESCOCO("Pescoço", "cm", 5.0, 300.0),
    OMBROS("Ombros", "cm", 5.0, 300.0),
    PEITO("Peito", "cm", 5.0, 300.0),
    BRACO("Braço", "cm", 5.0, 300.0),
    ANTEBRACO("Antebraço", "cm", 5.0, 300.0),
    CINTURA("Cintura", "cm", 5.0, 300.0),
    QUADRIL("Quadril", "cm", 5.0, 300.0),
    COXA("Coxa", "cm", 5.0, 300.0),
    PANTURRILHA("Panturrilha", "cm", 5.0, 300.0);

    fun valor(m: Medida): Double? = when (this) {
        PESO -> m.pesoKg
        GORDURA -> m.gorduraPct
        PESCOCO -> m.pescocoCm
        OMBROS -> m.ombrosCm
        PEITO -> m.peitoCm
        BRACO -> m.bracoCm
        ANTEBRACO -> m.antebracoCm
        CINTURA -> m.cinturaCm
        QUADRIL -> m.quadrilCm
        COXA -> m.coxaCm
        PANTURRILHA -> m.panturrilhaCm
    }

    fun com(m: Medida, v: Double?): Medida = when (this) {
        PESO -> m.copy(pesoKg = v)
        GORDURA -> m.copy(gorduraPct = v)
        PESCOCO -> m.copy(pescocoCm = v)
        OMBROS -> m.copy(ombrosCm = v)
        PEITO -> m.copy(peitoCm = v)
        BRACO -> m.copy(bracoCm = v)
        ANTEBRACO -> m.copy(antebracoCm = v)
        CINTURA -> m.copy(cinturaCm = v)
        QUADRIL -> m.copy(quadrilCm = v)
        COXA -> m.copy(coxaCm = v)
        PANTURRILHA -> m.copy(panturrilhaCm = v)
    }
}

/** RF09 — Calculos e validacoes do corpo. */
object Corpo {

    enum class ClasseImc(val rotulo: String) {
        ABAIXO("Abaixo do peso"), NORMAL("Peso normal"), SOBREPESO("Sobrepeso"), OBESIDADE("Obesidade")
    }

    /** IMC = peso / altura² (m). Nulo sem peso ou altura. */
    fun imc(pesoKg: Double?, alturaCm: Double?): Double? {
        if (pesoKg == null || alturaCm == null || alturaCm <= 0) return null
        val m = alturaCm / 100
        return pesoKg / (m * m)
    }

    /** Faixas da OMS para adultos. */
    fun classeImc(imc: Double): ClasseImc = when {
        imc < 18.5 -> ClasseImc.ABAIXO
        imc < 25 -> ClasseImc.NORMAL
        imc < 30 -> ClasseImc.SOBREPESO
        else -> ClasseImc.OBESIDADE
    }

    /** Idade completa em anos na data [hoje]. Nulo se alguma data for invalida. */
    fun idade(nascimento: String, hoje: String): Int? {
        val n = partes(nascimento) ?: return null
        val h = partes(hoje) ?: return null
        var anos = h.first - n.first
        if (h.second < n.second || (h.second == n.second && h.third < n.third)) anos--
        return anos
    }

    private fun partes(iso: String): Triple<Int, Int, Int>? {
        val p = iso.split("-")
        if (p.size != 3) return null
        val (a, m, d) = p.map { it.toIntOrNull() ?: return null }
        if (m !in 1..12 || d !in 1..31) return null
        return Triple(a, m, d)
    }

    /** Registros do mais recente para o mais antigo (data ISO ordena como texto). */
    fun ordenar(medidas: List<Medida>): List<Medida> = medidas.sortedByDescending { it.data }

    /** Ultimo valor registrado do [campo], com a data. */
    fun atual(medidas: List<Medida>, campo: CampoMedida): Pair<String, Double>? =
        ordenar(medidas).firstNotNullOfOrNull { m -> campo.valor(m)?.let { m.data to it } }

    /**
     * Variacao do [campo] desde [desde]: ultimo valor menos o ultimo valor registrado ate
     * [desde] (inclusive). Nulo sem um dos dois.
     */
    fun variacao(medidas: List<Medida>, campo: CampoMedida, desde: String): Double? {
        val atual = atual(medidas, campo) ?: return null
        val base = ordenar(medidas).filter { it.data <= desde }.firstNotNullOfOrNull { campo.valor(it) } ?: return null
        return atual.second - base
    }

    /** Pontos (data, valor) do [campo] em ordem cronologica, para o grafico. */
    fun serie(medidas: List<Medida>, campo: CampoMedida, desde: String? = null): List<Pair<String, Double>> =
        medidas.sortedBy { it.data }
            .filter { desde == null || it.data >= desde }
            .mapNotNull { m -> campo.valor(m)?.let { m.data to it } }

    /** Primeiro e ultimo registro do [campo] (data, valor); nulo sem registro. Com um so, os dois sao iguais. */
    fun comparacao(medidas: List<Medida>, campo: CampoMedida): Pair<Pair<String, Double>, Pair<String, Double>>? {
        val pontos = serie(medidas, campo)
        return if (pontos.isEmpty()) null else pontos.first() to pontos.last()
    }

    /** Data do registro mais recente (qualquer campo), ou nulo. */
    fun ultimaData(medidas: List<Medida>): String? = medidas.filter { !it.vazia }.maxOfOrNull { it.data }

    /** Mensagem de erro do perfil, ou nulo se valido. */
    fun validar(p: Perfil, hoje: String): String? {
        if (p.nome != null && p.nome.length > 80) return "Nome muito longo."
        p.alturaCm?.let { if (it !in 50.0..260.0) return "Altura deve estar entre 50 e 260 cm." }
        p.nascimento?.let { n ->
            val idade = idade(n, hoje) ?: return "Data de nascimento inválida."
            if (n > hoje || idade > 120) return "Data de nascimento inválida."
            if (idade < 10) return "É preciso ter pelo menos 10 anos."
        }
        if (p.objetivos.distinct().size != p.objetivos.size) return "Objetivo repetido."
    if (p.descansoPadraoS !in 0..900) return "Descanso padrão deve estar entre 0 e 900 segundos."
        p.metaTreinosSemana?.let { if (it !in 1..14) return "Meta deve estar entre 1 e 14 treinos por semana." }
        return null
    }

    /** Mensagem de erro do registro de medidas, ou nulo se valido. */
    fun validar(m: Medida, hoje: String): String? {
        if (partes(m.data) == null || m.data > hoje) return "Data inválida."
        if (m.vazia) return "Preencha pelo menos um campo."
        for (c in CampoMedida.entries) {
            val v = c.valor(m) ?: continue
            if (v < c.minimo || v > c.maximo) {
                return "${c.rotulo} deve estar entre ${c.minimo.toInt()} e ${c.maximo.toInt()} ${c.unidade}."
            }
        }
        return null
    }
}

/**
 * RF15 — Lembrete para registrar as medidas a cada [semanas] semanas (0 = desligado).
 * Dias contados em epoch day (dias desde 1970-01-01).
 */
object LembreteMedidas {
    /** Opcoes oferecidas na tela, em semanas; 0 = desligado. */
    val OPCOES = listOf(0, 2, 4, 8)

    /** Dia em que o lembrete vence; sem nenhum registro, vence hoje. Nulo se desligado. */
    fun vencimento(ultimoRegistro: Long?, semanas: Int, hoje: Long): Long? =
        if (semanas <= 0) null else ultimoRegistro?.plus(semanas * 7L) ?: hoje

    /** O Inicio mostra o lembrete: venceu e nao foi adiado para depois de hoje. */
    fun devido(ultimoRegistro: Long?, semanas: Int, hoje: Long, adiadoAte: Long?): Boolean {
        val vence = vencimento(ultimoRegistro, semanas, hoje) ?: return false
        return vence <= hoje && (adiadoAte == null || adiadoAte < hoje)
    }

    fun rotulo(semanas: Int): String = when (semanas) {
        0 -> "Desligado"
        1 -> "Toda semana"
        else -> "A cada $semanas semanas"
    }
}
