# TP7 : construit toutes les images Docker dans le Docker de Minikube.
# A lancer depuis la racine du projet (PowerShell) : .\build-images.ps1
# Equivalent PowerShell de : eval $(minikube docker-env)
& minikube -p minikube docker-env --shell powershell | Invoke-Expression

$services = "eureka-server", "config-server", "demo", "order-service", "zuul-gateway", "command-side", "query-side"

foreach ($s in $services) {
    Write-Host "=== Build de $s ===" -ForegroundColor Cyan
    docker build -t "${s}:v1" ".\$s"
    if ($LASTEXITCODE -ne 0) {
        Write-Host "Echec du build de $s" -ForegroundColor Red
        break
    }
}

Write-Host "Images disponibles :" -ForegroundColor Green
docker images --format "{{.Repository}}:{{.Tag}}" | Select-String ":v1"
