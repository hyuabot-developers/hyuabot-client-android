package app.kobuggi.hyuabot.presentation

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kobuggi.hyuabot.ShuttleRealtimePageQuery
import app.kobuggi.hyuabot.type.ShuttleLimitInput
import app.kobuggi.hyuabot.type.ShuttleStopInput
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.core.Observable
import io.reactivex.rxjava3.disposables.CompositeDisposable
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit


class MainViewModel(private val apolloClient: ApolloClient, private val stopID: String): ViewModel() {
    private val _firstItem = MutableLiveData<ShuttleRealtimePageQuery.Entry?>(null)
    private val _secondItem = MutableLiveData<ShuttleRealtimePageQuery.Entry?>(null)
    private val _thirdItem = MutableLiveData<ShuttleRealtimePageQuery.Entry?>(null)
    private val _fourthItem = MutableLiveData<ShuttleRealtimePageQuery.Entry?>(null)
    private val _result = MutableLiveData<List<ShuttleRealtimePageQuery.Entry>>(emptyList())
    private val _isLoading = MutableLiveData(true)
    private val _disposable = CompositeDisposable()

    val firstItem: LiveData<ShuttleRealtimePageQuery.Entry?> get() = _firstItem
    val secondItem: LiveData<ShuttleRealtimePageQuery.Entry?> get() = _secondItem
    val thirdItem: LiveData<ShuttleRealtimePageQuery.Entry?> get() = _thirdItem
    val fourthItem: LiveData<ShuttleRealtimePageQuery.Entry?> get() = _fourthItem
    val result: LiveData<List<ShuttleRealtimePageQuery.Entry>> get() = _result
    val isLoading: LiveData<Boolean> get() = _isLoading

    private fun fetchData() {
        val now = LocalDateTime.now(ZoneId.of("Asia/Seoul"))
        viewModelScope.launch {
            try {
                val response = apolloClient.query(ShuttleRealtimePageQuery(
                    stops = getStop().map {
                        ShuttleStopInput(
                            name = it,
                            limit = ShuttleLimitInput(
                                destination = Optional.present(1),
                            )
                        )
                    },
                    after = Optional.present(now.toLocalTime())
                )).fetchPolicy(FetchPolicy.NetworkOnly).execute()
                response.data?.shuttle?.stops?.let { stops ->
                    // The server can omit a stop or a destination bucket (e.g. after the last bus), so look
                    // them up leniently and clear the slot instead of throwing and skipping the whole update.
                    fun next(stopName: String, destination: String) = entries(stops, stopName, destination).firstOrNull()
                    when (stopID) {
                        "dormitory" -> {
                            _firstItem.value = next("dormitory_o", "STATION")
                            _secondItem.value = next("dormitory_o", "TERMINAL")
                            _thirdItem.value = next("dormitory_o", "JUNGANG")
                            _fourthItem.value = null
                        }
                        "shuttlecock" -> {
                            _firstItem.value = next("shuttlecock_o", "STATION")
                            _secondItem.value = next("shuttlecock_o", "TERMINAL")
                            _thirdItem.value = next("shuttlecock_o", "JUNGANG")
                            _fourthItem.value = next("shuttlecock_i", "CAMPUS")
                        }
                        "station" -> {
                            _firstItem.value = next("station", "CAMPUS")
                            _secondItem.value = next("station", "TERMINAL")
                            _thirdItem.value = next("station", "JUNGANG")
                            _fourthItem.value = null
                        }
                        "terminal" -> _result.value = entries(stops, "terminal", "CAMPUS")
                        "jungang" -> _result.value = entries(stops, "jungang_stn", "CAMPUS")
                    }
                }
            } catch (error: Exception) {
                error.printStackTrace()
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun entries(
        stops: List<ShuttleRealtimePageQuery.Stop>,
        stopName: String,
        destination: String,
    ): List<ShuttleRealtimePageQuery.Entry> =
        stops.firstOrNull { it.name == stopName }
            ?.timetable?.destination
            ?.firstOrNull { it.destination == destination }
            ?.entries
            .orEmpty()

    fun start() {
        _disposable.add(
            Observable.interval(0, 1, TimeUnit.MINUTES)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe{
                    try {
                        fetchData()
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
        )
    }

    fun stop() { _disposable.clear() }

    private fun getStop(): List<String> {
        return when(stopID) {
            "dormitory" -> listOf("dormitory_o")
            "shuttlecock" -> listOf("shuttlecock_o", "shuttlecock_i")
            "station" -> listOf("station")
            "terminal" -> listOf("terminal")
            "jungang" -> listOf("jungang_stn")
            else -> listOf()
        }
    }

    override fun onCleared() {
        super.onCleared()
        stop()
    }
}
