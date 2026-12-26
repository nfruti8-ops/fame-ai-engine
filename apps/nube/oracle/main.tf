# Servidor gratuito de FAME en Oracle Cloud, para Resource Manager: se crea con botones, sin terminal. Guía: docs/ORACLE.md
# Pide solo lo que entra en «Always Free»: 2 OCPU y 12 GB Ampere, y un disco de 50 GB.
terraform {
  required_version = ">= 1.2"
  required_providers {
    oci = { source = "oracle/oci" }
  }
}

variable "tenancy_ocid" { type = string }
variable "compartment_ocid" { type = string }
variable "region" { type = string }

provider "oci" { region = var.region }

data "oci_identity_availability_domains" "zonas" { compartment_id = var.tenancy_ocid }

data "oci_core_images" "ubuntu" {
  compartment_id           = var.compartment_ocid
  operating_system         = "Canonical Ubuntu"
  operating_system_version = "24.04"
  shape                    = "VM.Standard.A1.Flex"
  sort_by                  = "TIMECREATED"
  sort_order               = "DESC"
}

resource "oci_core_vcn" "red" {
  compartment_id = var.compartment_ocid
  display_name   = "fame-servidor"
  cidr_blocks    = ["10.0.0.0/16"]
}

resource "oci_core_internet_gateway" "salida" {
  compartment_id = var.compartment_ocid
  vcn_id         = oci_core_vcn.red.id
  display_name   = "fame-servidor"
}

resource "oci_core_default_route_table" "rutas" {
  manage_default_resource_id = oci_core_vcn.red.default_route_table_id
  route_rules {
    destination       = "0.0.0.0/0"
    destination_type  = "CIDR_BLOCK"
    network_entity_id = oci_core_internet_gateway.salida.id
  }
}

# Solo entra el puerto del servidor; el de administración queda cerrado.
resource "oci_core_default_security_list" "puertas" {
  manage_default_resource_id = oci_core_vcn.red.default_security_list_id
  ingress_security_rules {
    source   = "0.0.0.0/0"
    protocol = "6"
    tcp_options {
      min = 8085
      max = 8085
    }
  }
  egress_security_rules {
    destination = "0.0.0.0/0"
    protocol    = "all"
  }
}

resource "oci_core_subnet" "publica" {
  compartment_id = var.compartment_ocid
  vcn_id         = oci_core_vcn.red.id
  display_name   = "fame-servidor"
  cidr_block     = "10.0.0.0/24"
}

resource "oci_core_instance" "fame" {
  compartment_id      = var.compartment_ocid
  availability_domain = data.oci_identity_availability_domains.zonas.availability_domains[0].name
  display_name        = "fame"
  shape               = "VM.Standard.A1.Flex"
  shape_config {
    ocpus         = 2
    memory_in_gbs = 12
  }
  source_details {
    source_type             = "image"
    source_id               = data.oci_core_images.ubuntu.images[0].id
    boot_volume_size_in_gbs = 50
  }
  create_vnic_details {
    subnet_id        = oci_core_subnet.publica.id
    assign_public_ip = true
  }
  metadata = {
    user_data = base64encode("#!/bin/bash\ncurl -fsSL --retry 10 --retry-all-errors https://raw.githubusercontent.com/nfruti8-ops/fame-ai-engine/claude/app-sin-configurar/apps/nube/oracle.sh | bash\n")
  }
  # Sin red de salida al encender, la instalación no arrancaría.
  depends_on = [oci_core_default_route_table.rutas, oci_core_default_security_list.puertas]
  # Una imagen más nueva no es motivo para rehacer el servidor.
  lifecycle { ignore_changes = [source_details[0].source_id, metadata] }
}

output "direccion_para_claude" { value = oci_core_instance.fame.public_ip }
