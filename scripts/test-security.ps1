param(
  [string]$Gateway  = "http://localhost:8888",
  [string]$Keycloak = "http://localhost:8180",
  [string]$Realm    = "hiddenpath",
  [string]$ClientId = "hiddenpath-frontend"
)

function Get-Token($user, $pass) {
  (Invoke-RestMethod -Method Post `
    -Uri "$Keycloak/realms/$Realm/protocol/openid-connect/token" `
    -Body @{grant_type="password"; client_id=$ClientId; username=$user; password=$pass}).access_token
}

function Get-Code($method, $url, $token) {
  $args = @("-s","-o","NUL","-w","%{http_code}","-X",$method)
  if ($token) { $args += @("-H","Authorization: Bearer $token") }
  & curl.exe @args $url
}

$tokens = @{
  traveler = Get-Token "traveler1" "pass123"
  admin    = Get-Token "admin1"    "pass123"
}

$id   = [guid]::NewGuid()
$base = "$Gateway/experience-service/api/experiences"

$tests = @(
  @{ Name="GET list sans jeton";        M="GET"; U=$base;                     T=$null;             Exp=401 },
  @{ Name="GET list traveler";          M="GET"; U=$base;                     T=$tokens.traveler;  Exp=200 },
  @{ Name="GET instance sans jeton";    M="GET"; U="$base/instance";          T=$null;             Exp=200 },
  @{ Name="PUT publish traveler";       M="PUT"; U="$base/$id/publish";       T=$tokens.traveler;  Exp=403 },
  @{ Name="PUT publish admin";          M="PUT"; U="$base/$id/publish";       T=$tokens.admin;     Exp=404 },
  @{ Name="DELETE traveler";            M="DELETE"; U="$base/$id";            T=$tokens.traveler;  Exp=403 }
)

$fail = 0
foreach ($t in $tests) {
  $code = [int](Get-Code $t.M $t.U $t.T)
  $ok = $code -eq $t.Exp
  if (-not $ok) { $fail++ }
  "{0,-5} {1,-26} attendu={2} obtenu={3}" -f ($(if($ok){"PASS"}else{"FAIL"})), $t.Name, $t.Exp, $code
}
exit $fail
